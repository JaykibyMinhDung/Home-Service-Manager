package com.movingservice.order;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderRequests {

    private OrderRequests() {
    }

    public enum VnpayPaymentType {
        DEPOSIT,
        FULL
    }

    public record Estimate(
            @NotNull(message = "Nhập quãng đường")
            @Positive(message = "Quãng đường phải lớn hơn 0")
            Double distanceKm,

            @NotNull(message = "Nhập số tầng nơi đi")
            @Min(value = 0, message = "Số tầng từ 0 trở lên")
            Integer pickupFloor,

            @NotNull(message = "Nhập số tầng nơi đến")
            @Min(value = 0, message = "Số tầng từ 0 trở lên")
            Integer deliveryFloor,

            @NotNull(message = "Chọn loại xe")
            Long vehicleTypeId,

            List<Long> extraServiceIds) {
    }

    public record Create(
            @NotBlank(message = "Địa chỉ nơi đi không được để trống")
            @Size(max = 255, message = "Địa chỉ nơi đi tối đa 255 ký tự")
            String pickupAddress,

            @NotBlank(message = "Địa chỉ nơi đến không được để trống")
            @Size(max = 255, message = "Địa chỉ nơi đến tối đa 255 ký tự")
            String deliveryAddress,

            @NotNull(message = "Chọn ngày giờ chuyển")
            @Future(message = "Ngày giờ chuyển phải ở tương lai")
            LocalDateTime movingTime,

            @NotNull(message = "Nhập quãng đường")
            @Positive(message = "Quãng đường phải lớn hơn 0")
            Double distanceKm,

            @NotNull(message = "Nhập số tầng nơi đi")
            @Min(value = 0, message = "Số tầng từ 0 trở lên")
            Integer pickupFloor,

            @NotNull(message = "Nhập số tầng nơi đến")
            @Min(value = 0, message = "Số tầng từ 0 trở lên")
            Integer deliveryFloor,

            @NotNull(message = "Chọn loại xe")
            Long vehicleTypeId,

            List<Long> extraServiceIds,

            @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
            String note) {

        Estimate toEstimate() {
            return new Estimate(distanceKm, pickupFloor, deliveryFloor, vehicleTypeId, extraServiceIds);
        }
    }

    public record Cancel(
            @NotBlank(message = "Nhập lý do hủy")
            @Size(max = 500, message = "Lý do hủy tối đa 500 ký tự")
            String reason) {
    }

    public record Confirm(
            @NotNull(message = "Nhập giá chốt")
            @Positive(message = "Giá chốt phải lớn hơn 0")
            BigDecimal finalPrice,

            @NotNull(message = "Chọn xe phân công")
            Long vehicleId,

            @NotEmpty(message = "Chọn ít nhất một nhân sự")
            List<Long> workerIds) {
    }

    public record RecordPayment(
            @NotNull(message = "Nhập số tiền")
            @Positive(message = "Số tiền phải lớn hơn 0")
            BigDecimal amount,

            @NotNull(message = "Chọn phương thức thanh toán")
            Payment.Method method,

            @Size(max = 255, message = "Ghi chú tối đa 255 ký tự")
            String note) {
    }

    public record VnpayPayment(@NotNull(message = "Chọn đặt cọc hoặc trả đủ") VnpayPaymentType type) {
    }
}
