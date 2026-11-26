package com.movingservice.order;

import com.movingservice.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Một lần thanh toán của đơn: nhân viên ghi tay (tiền mặt, chuyển khoản) hoặc khách trả online qua VNPay.
 * Trạng thái thanh toán của đơn được tính từ tổng các lần SUCCESS so với giá chốt.
 */
@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
public class Payment {

    public enum Method {
        CASH,      // Tiền mặt
        TRANSFER,  // Chuyển khoản
        VNPAY      // Thanh toán online qua VNPay
    }

    public enum Status {
        PENDING,  // Đang chờ kết quả từ VNPay
        SUCCESS,  // Thành công
        FAILED    // Thất bại hoặc khách hủy giao dịch
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    @Column(nullable = false, precision = 12, scale = 0)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Method method;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Status status;

    /** Mã tham chiếu hệ thống gửi sang VNPay. Chỉ có với lần thanh toán VNPAY. */
    @Column(unique = true, length = 50)
    private String txnRef;

    /** Mã giao dịch VNPay trả về. */
    @Column(length = 50)
    private String gatewayTxnNo;

    @Column(length = 255)
    private String note;

    /** Nhân viên ghi nhận. Trống với thanh toán online. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by")
    private User recordedBy;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    /** Thời điểm thanh toán thành công. */
    private LocalDateTime paidAt;
}
