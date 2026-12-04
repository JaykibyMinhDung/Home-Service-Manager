package com.movingservice.order;

import com.movingservice.common.ApiException;
import com.movingservice.common.ApiResponse;
import com.movingservice.order.OrderResponses.PaymentResult;
import com.movingservice.order.PaymentService.VnpayResult;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments/vnpay")
@RequiredArgsConstructor
public class VnpayController {

    private final PaymentService paymentService;

    @GetMapping("/return")
    public ApiResponse<PaymentResult> handleReturn(@RequestParam Map<String, String> params) {
        VnpayResult result = paymentService.handleVnpayResult(params);
        switch (result.outcome()) {
            case INVALID_SIGNATURE -> throw ApiException.badRequest("Chữ ký của kết quả thanh toán không hợp lệ");
            case NOT_FOUND -> throw ApiException.notFound("Không tìm thấy giao dịch");
            case INVALID_AMOUNT -> throw ApiException.badRequest("Số tiền của kết quả thanh toán không khớp");
            default -> {
            }
        }
        Payment payment = result.payment();
        boolean success = payment.getStatus() == Payment.Status.SUCCESS;
        return ApiResponse.ok(new PaymentResult(
                success,
                payment.getOrder().getId(),
                payment.getAmount(),
                success ? "Thanh toán thành công" : "Thanh toán không thành công"));
    }

    /** VNPay quy định định dạng trả lời riêng cho IPN, nên API này không bọc trong ApiResponse. */
    @GetMapping("/ipn")
    public Map<String, String> handleIpn(@RequestParam Map<String, String> params) {
        try {
            return switch (paymentService.handleVnpayResult(params).outcome()) {
                case PROCESSED -> ipn("00", "Confirm Success");
                case ALREADY_PROCESSED -> ipn("02", "Order already confirmed");
                case INVALID_SIGNATURE -> ipn("97", "Invalid signature");
                case NOT_FOUND -> ipn("01", "Order not found");
                case INVALID_AMOUNT -> ipn("04", "Invalid amount");
            };
        } catch (RuntimeException e) {
            return ipn("99", "Unknown error");
        }
    }

    private Map<String, String> ipn(String code, String message) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("RspCode", code);
        body.put("Message", message);
        return body;
    }
}
