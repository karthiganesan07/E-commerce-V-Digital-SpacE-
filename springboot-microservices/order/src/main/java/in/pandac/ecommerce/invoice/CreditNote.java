package in.pandac.ecommerce.invoice;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "credit_note")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreditNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "credit_note_number", nullable = false, unique = true, length = 64)
    private String creditNoteNumber;

    @Column(name = "invoice_id", nullable = false)
    private Long invoiceId;

    @Column(name = "invoice_number", nullable = false, length = 64)
    private String invoiceNumber;

    @Column(name = "order_id", nullable = false)
    private Integer orderId;

    @Column(name = "order_reference", nullable = false, length = 128)
    private String orderReference;

    @Column(name = "customer_id", nullable = false, length = 128)
    private String customerId;

    @Column(name = "refund_reference_id", nullable = false, unique = true, length = 128)
    private String refundReferenceId;

    @Column(name = "refund_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "taxable_adjustment", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableAdjustment;

    @Column(name = "gst_rate", nullable = false, precision = 6, scale = 2)
    private BigDecimal gstRate;

    @Column(name = "cgst_adjustment", nullable = false, precision = 14, scale = 2)
    private BigDecimal cgstAdjustment;

    @Column(name = "sgst_adjustment", nullable = false, precision = 14, scale = 2)
    private BigDecimal sgstAdjustment;

    @Column(name = "igst_adjustment", nullable = false, precision = 14, scale = 2)
    private BigDecimal igstAdjustment;

    @Column(name = "total_tax_adjustment", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalTaxAdjustment;

    @Column(name = "supply_type", nullable = false, length = 16)
    private String supplyType;

    @Column(name = "currency", nullable = false, length = 8)
    @Builder.Default
    private String currency = "INR";

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "issued_date", nullable = false)
    private LocalDateTime issuedDate;

    @Column(name = "created_date", nullable = false, updatable = false)
    private LocalDateTime createdDate;
}
