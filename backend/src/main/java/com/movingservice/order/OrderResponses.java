package com.movingservice.order;

import com.movingservice.catalog.ExtraServiceResponse;
import com.movingservice.catalog.VehicleTypeResponse;
import com.movingservice.fleet.VehicleResponse;
import com.movingservice.fleet.WorkerResponse;
import com.movingservice.user.UserResponse;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderResponses {

    private OrderResponses() {
    }

    public record PriceEstimate(
            BigDecimal basePrice, BigDecimal distanceFee, BigDecimal floorFee, BigDecimal servicesFee, BigDecimal total) {
    }

    public record PaymentItem(
            Long id,
            BigDecimal amount,
            Payment.Method method,
            Payment.Status status,
            String note,
            String gatewayTxnNo,
            String recordedBy,
            LocalDateTime createdAt,
            LocalDateTime paidAt) {

        static PaymentItem from(Payment payment) {
            return new PaymentItem(
                    payment.getId(),
                    payment.getAmount(),
                    payment.getMethod(),
                    payment.getStatus(),
                    payment.getNote(),
                    payment.getGatewayTxnNo(),
                    payment.getRecordedBy() == null ? null : payment.getRecordedBy().getFullName(),
                    payment.getCreatedAt(),
                    payment.getPaidAt());
        }
    }

    public record OrderDetail(
            Long id,
            UserResponse customer,
            String pickupAddress,
            String deliveryAddress,
            LocalDateTime movingTime,
            double distanceKm,
            int pickupFloor,
            int deliveryFloor,
            VehicleTypeResponse vehicleType,
            List<ExtraServiceResponse> extraServices,
            String note,
            BigDecimal estimatedPrice,
            BigDecimal finalPrice,
            Order.Status status,
            Order.PaymentStatus paymentStatus,
            BigDecimal paidAmount,
            BigDecimal remainingAmount,
            BigDecimal depositAmount,
            List<PaymentItem> payments,
            VehicleResponse vehicle,
            List<WorkerResponse> workers,
            String cancelReason,
            LocalDateTime createdAt) {
    }

    public record VnpayLink(Long paymentId, BigDecimal amount, String paymentUrl) {
    }

    public record PaymentResult(boolean success, Long orderId, BigDecimal amount, String message) {
    }
}
