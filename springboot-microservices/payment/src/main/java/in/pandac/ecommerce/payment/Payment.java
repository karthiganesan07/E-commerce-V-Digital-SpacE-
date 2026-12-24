package in.pandac.ecommerce.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@AllArgsConstructor
@Builder
@Getter
@Setter
@Entity
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor
public class Payment {

    @Id
    @GeneratedValue
    private Integer id;

    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    private Integer orderId;

    private String orderReference;

    private String customerId;

    @Column(unique = true, nullable = false, length = 128)
    private String transactionId;

    @Column(unique = true, length = 255)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentStatus status;

    @Column(length = 500)
    private String failureReason;

    @Column(nullable = false, length = 64)
    private String providerName;

    @Column(nullable = false, length = 16)
    @Builder.Default
    private String currency = "INR";

    @Column(unique = true, length = 128)
    private String razorpayOrderId;

    @Column(unique = true, length = 128)
    private String razorpayPaymentId;

    @Column(length = 256)
    private String razorpaySignature;

    @Column(unique = true, length = 128)
    private String refundId;

    private BigDecimal refundAmount;

    @Column(length = 32)
    private String refundStatus;

    @Column(length = 500)
    private String refundError;

    private LocalDateTime refundInitiatedAt;

    private LocalDateTime refundedAt;

    private LocalDateTime collectedAt;

    @Column(length = 128)
    private String collectedBy;

    @Column(length = 128)
    private String collectionReference;

    @CreatedDate
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdDate;

    @LastModifiedDate
    @Column(insertable = false)
    private LocalDateTime lastModifiedDate;
}
