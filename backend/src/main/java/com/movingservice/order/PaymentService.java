package com.movingservice.order;

import com.movingservice.common.ApiException;
import com.movingservice.order.OrderRequests.VnpayPaymentType;
import com.movingservice.order.OrderResponses.OrderDetail;
import com.movingservice.order.OrderResponses.VnpayLink;
import com.movingservice.user.UserService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    public enum VnpayOutcome {
        PROCESSED,
        ALREADY_PROCESSED,
        INVALID_SIGNATURE,
        NOT_FOUND,
        INVALID_AMOUNT
    }

    public record VnpayResult(VnpayOutcome outcome, Payment payment) {
    }

    private final OrderService orderService;
    private final PaymentRepository paymentRepository;
    private final UserService userService;
    private final VnpayClient vnpayClient;

    @Transactional
    public OrderDetail record(Long orderId, String staffEmail, OrderRequests.RecordPayment request) {
        Order order = orderService.getOrder(orderId);
        requirePayable(order);
        if (request.method() == Payment.Method.VNPAY) {
            throw ApiException.badRequest("Chỉ ghi tay được tiền mặt hoặc chuyển khoản");
        }
        if (request.amount().stripTrailingZeros().scale() > 0) {
            throw ApiException.badRequest("Số tiền phải là số nguyên");
        }
        BigDecimal remaining = remaining(order);
        if (request.amount().compareTo(remaining) > 0) {
            throw ApiException.conflict("Số tiền vượt số còn lại của đơn (" + remaining.toPlainString() + "đ)");
        }
        String note = request.note() == null ? "" : request.note().trim();

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(request.amount());
        payment.setMethod(request.method());
        payment.setStatus(Payment.Status.SUCCESS);
        payment.setNote(note.isEmpty() ? null : note);
        payment.setRecordedBy(userService.getByEmail(staffEmail));
        payment.setPaidAt(LocalDateTime.now());
        paymentRepository.save(payment);
        recalculate(order);
        return orderService.toDetail(order);
    }

    @Transactional
    public OrderDetail delete(Long orderId, Long paymentId) {
        Order order = orderService.getOrder(orderId);
        Payment payment = paymentRepository.findById(paymentId)
                .filter(found -> found.getOrder().getId().equals(orderId))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy lần thanh toán"));
        if (payment.getMethod() == Payment.Method.VNPAY) {
            throw ApiException.conflict("Không xóa được lần thanh toán qua VNPay");
        }
        paymentRepository.delete(payment);
        paymentRepository.flush();
        recalculate(order);
        return orderService.toDetail(order);
    }

    @Transactional
    public VnpayLink createVnpayLink(String email, Long orderId, VnpayPaymentType type, String ipAddress) {
        Order order = orderService.ownedOrder(email, orderId);
        requirePayable(order);
        if (!vnpayClient.isConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Hệ thống chưa cấu hình cổng thanh toán VNPay");
        }

        List<Payment> payments = paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderId);
        LocalDateTime expiredBefore = LocalDateTime.now().minusMinutes(vnpayClient.expireMinutes());
        for (Payment payment : payments) {
            if (payment.getStatus() != Payment.Status.PENDING) {
                continue;
            }
            if (payment.getCreatedAt().isBefore(expiredBefore)) {
                payment.setStatus(Payment.Status.FAILED);
            } else {
                throw ApiException.conflict(
                        "Đơn đang có một giao dịch VNPay chờ thanh toán. Hãy hoàn tất giao dịch đó hoặc thử lại sau "
                                + vnpayClient.expireMinutes() + " phút.");
            }
        }

        BigDecimal paid = orderService.paidAmount(payments);
        BigDecimal remaining = order.getFinalPrice().subtract(paid);
        if (remaining.signum() <= 0) {
            throw ApiException.conflict("Đơn đã được thanh toán đủ");
        }
        BigDecimal amount = remaining;
        if (type == VnpayPaymentType.DEPOSIT) {
            if (paid.signum() > 0) {
                throw ApiException.conflict("Đơn đã có lần thanh toán, chỉ còn lựa chọn trả đủ số còn lại");
            }
            amount = orderService.depositAmount(order).min(remaining);
        }

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(amount);
        payment.setMethod(Payment.Method.VNPAY);
        payment.setStatus(Payment.Status.PENDING);
        payment.setTxnRef("DH" + orderId + "T" + System.currentTimeMillis());
        paymentRepository.save(payment);

        String url = vnpayClient.buildPaymentUrl(
                payment.getTxnRef(), amount, "Thanh toan don hang " + orderId, ipAddress);
        return new VnpayLink(payment.getId(), amount, url);
    }

    @Transactional
    public VnpayResult handleVnpayResult(Map<String, String> params) {
        if (!vnpayClient.verify(params)) {
            return new VnpayResult(VnpayOutcome.INVALID_SIGNATURE, null);
        }
        Payment payment = paymentRepository.findByTxnRef(params.getOrDefault("vnp_TxnRef", "")).orElse(null);
        if (payment == null) {
            return new VnpayResult(VnpayOutcome.NOT_FOUND, null);
        }
        String expectedAmount = payment.getAmount().multiply(BigDecimal.valueOf(100)).toBigInteger().toString();
        if (!expectedAmount.equals(params.get("vnp_Amount"))) {
            return new VnpayResult(VnpayOutcome.INVALID_AMOUNT, payment);
        }
        if (payment.getStatus() != Payment.Status.PENDING) {
            return new VnpayResult(VnpayOutcome.ALREADY_PROCESSED, payment);
        }

        String transactionStatus = params.get("vnp_TransactionStatus");
        boolean success = "00".equals(params.get("vnp_ResponseCode"))
                && (transactionStatus == null || "00".equals(transactionStatus));
        payment.setStatus(success ? Payment.Status.SUCCESS : Payment.Status.FAILED);
        payment.setGatewayTxnNo(params.get("vnp_TransactionNo"));
        if (success) {
            payment.setPaidAt(LocalDateTime.now());
        }
        paymentRepository.flush();
        recalculate(payment.getOrder());
        return new VnpayResult(VnpayOutcome.PROCESSED, payment);
    }

    private void requirePayable(Order order) {
        boolean payable = order.getStatus() == Order.Status.CONFIRMED
                || order.getStatus() == Order.Status.IN_PROGRESS
                || order.getStatus() == Order.Status.COMPLETED;
        if (!payable || order.getFinalPrice() == null) {
            throw ApiException.conflict("Chỉ thanh toán được cho đơn đã xác nhận và chưa bị hủy");
        }
    }

    private BigDecimal remaining(Order order) {
        List<Payment> payments = paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(order.getId());
        return order.getFinalPrice().subtract(orderService.paidAmount(payments));
    }

    private void recalculate(Order order) {
        BigDecimal paid = orderService.paidAmount(
                paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(order.getId()));
        if (paid.signum() == 0) {
            order.setPaymentStatus(Order.PaymentStatus.UNPAID);
        } else if (order.getFinalPrice() != null && paid.compareTo(order.getFinalPrice()) >= 0) {
            order.setPaymentStatus(Order.PaymentStatus.PAID);
        } else {
            order.setPaymentStatus(Order.PaymentStatus.DEPOSITED);
        }
    }
}
