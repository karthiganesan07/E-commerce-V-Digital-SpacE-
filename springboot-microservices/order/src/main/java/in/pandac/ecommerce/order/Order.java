package in.pandac.ecommerce.order;

import in.pandac.ecommerce.orderline.OrderLine;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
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
import java.util.List;

@AllArgsConstructor
@Builder
@Getter
@Setter
@Entity
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor
@Table(name = "customer_order")
public class Order {

    @Id
    @GeneratedValue
    private Integer id;

    @Column(unique = true, nullable = false)
    private String reference;

    @Column(unique = true, length = 255)
    private String idempotencyKey;

    private BigDecimal subtotalAmount;

    @Column(nullable = false)
    @Builder.Default
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(length = 64)
    private String couponCode;

    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    @Builder.Default
    private OrderStatus status = OrderStatus.CONFIRMED;

    @Column(length = 500)
    private String failureReason;

    private String customerId;

    private String shippingStreet;

    @Column(length = 64)
    private String shippingHouseNumber;

    @Column(length = 32)
    private String shippingZipCode;

    @Column(length = 150)
    private String shippingFullName;

    @Column(length = 32)
    private String shippingPhone;

    @Column(length = 100)
    private String shippingCity;

    @Column(length = 100)
    private String shippingState;

    @Column(length = 100)
    private String shippingCountry;

    @Column(length = 255)
    private String shippingLandmark;

    private BigDecimal bulkDiscountAmount;

    @Builder.Default
    private boolean codConfirmed = false;

    private LocalDateTime codCollectedAt;

    @Column(length = 128)
    private String codCollectedBy;

    private Integer paymentId;

    @Column(length = 128)
    private String refundId;

    private BigDecimal refundAmount;

    @Column(length = 32)
    @Builder.Default
    private String refundStatus = "NONE";

    @Column(length = 500)
    private String refundError;

    private LocalDateTime refundInitiatedAt;

    private LocalDateTime refundedAt;

    @OneToMany(mappedBy = "order")
    private List<OrderLine> orderLines;

    @CreatedDate
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdDate;

    @LastModifiedDate
    @Column(insertable = false)
    private LocalDateTime lastModifiedDate;
}
