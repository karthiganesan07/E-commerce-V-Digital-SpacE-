package in.pandac.ecommerce.invoice;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class InvoiceDtos {

    private InvoiceDtos() {}

    public record InvoiceResponse(
            Long id,
            String invoiceNumber,
            Integer orderId,
            String orderReference,
            String customerId,
            String customerName,
            String customerEmail,
            String billingAddress,
            String sellerName,
            String sellerGstin,
            String sellerAddress,
            String sellerState,
            String sellerStateCode,
            String sellerEmail,
            String placeOfSupply,
            String supplyType,
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal gstRate,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal totalTaxAmount,
            BigDecimal grandTotal,
            String couponCode,
            String paymentMethod,
            String paymentStatus,
            boolean taxInclusive,
            LocalDateTime invoiceDate,
            List<InvoiceLineResponse> lines,
            List<CreditNoteResponse> creditNotes
    ) {}

    public record InvoiceLineResponse(
            Long id,
            Integer productId,
            String productName,
            String sku,
            String hsnCode,
            double quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal,
            BigDecimal taxableAmount,
            BigDecimal gstRate,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount
    ) {}

    public record CreditNoteResponse(
            Long id,
            String creditNoteNumber,
            Long invoiceId,
            String invoiceNumber,
            Integer orderId,
            String orderReference,
            String customerId,
            String refundReferenceId,
            BigDecimal refundAmount,
            BigDecimal taxableAdjustment,
            BigDecimal gstRate,
            BigDecimal cgstAdjustment,
            BigDecimal sgstAdjustment,
            BigDecimal igstAdjustment,
            BigDecimal totalTaxAdjustment,
            String supplyType,
            String currency,
            String reason,
            LocalDateTime issuedDate
    ) {}

    public record GstBreakdown(
            BigDecimal taxableAmount,
            BigDecimal gstRate,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal totalTaxAmount,
            BigDecimal grandTotal,
            String supplyType
    ) {}
}
