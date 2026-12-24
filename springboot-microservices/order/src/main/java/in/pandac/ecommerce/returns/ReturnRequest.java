package in.pandac.ecommerce.returns;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "return_request")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rma_number", nullable = false, unique = true, length = 64)
    private String rmaNumber;

    @Column(name = "order_id", nullable = false)
    private Integer orderId;

    @Column(name = "order_reference", length = 255)
    private String orderReference;

    @Column(name = "order_line_id", nullable = false)
    private Integer orderLineId;

    @Column(name = "product_id", nullable = false)
    private Integer productId;

    @Column(name = "product_name", length = 255)
    private String productName;

    @Column(name = "customer_id", nullable = false, length = 128)
    private String customerId;

    @Column(name = "customer_email", length = 255)
    private String customerEmail;

    @Column(nullable = false)
    private double quantity;

    @Column(name = "refund_amount", nullable = false, precision = 38, scale = 2)
    private BigDecimal refundAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution_type", nullable = false, length = 32)
    private ReturnResolution resolutionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", nullable = false, length = 64)
    private ReturnReason reasonCode;

    @Column(name = "reason_details", length = 1000)
    private String reasonDetails;

    @Column(name = "evidence_url", length = 512)
    private String evidenceUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    @Builder.Default
    private ReturnStatus status = ReturnStatus.REQUESTED;

    @Enumerated(EnumType.STRING)
    @Column(name = "qc_result", length = 32)
    @Builder.Default
    private ReturnQcResult qcResult = ReturnQcResult.PENDING;

    @Column(name = "qc_notes", length = 500)
    private String qcNotes;

    @Column(name = "pickup_label", length = 255)
    private String pickupLabel;

    @Column(name = "pickup_carrier", length = 100)
    private String pickupCarrier;

    @Column(name = "pickup_scheduled_at")
    private LocalDateTime pickupScheduledAt;

    @Column(name = "refund_reference_id", length = 128)
    private String refundReferenceId;

    @Column(name = "credit_note_number", length = 64)
    private String creditNoteNumber;

    @Column(name = "replacement_order_id")
    private Integer replacementOrderId;

    @Column(name = "stock_restored", nullable = false)
    @Builder.Default
    private boolean stockRestored = false;

    @Column(name = "idempotency_key", unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "reviewed_by", length = 128)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "admin_notes", length = 1000)
    private String adminNotes;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null) status = ReturnStatus.REQUESTED;
        if (qcResult == null) qcResult = ReturnQcResult.PENDING;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
