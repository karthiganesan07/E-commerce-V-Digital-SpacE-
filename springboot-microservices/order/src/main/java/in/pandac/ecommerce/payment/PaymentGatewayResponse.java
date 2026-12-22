package in.pandac.ecommerce.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import in.pandac.ecommerce.order.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentGatewayResponse(
        Integer id,
        String transactionId,
        String idempotencyKey,
        Integer orderId,
        String orderReference,
        String customerId,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        String status,
        String failureReason,
        String providerName,
        LocalDateTime createdDate,
        LocalDateTime refundedAt,
        String refundId,
        BigDecimal refundAmount,
        String refundStatus,
        String refundError,
        LocalDateTime refundInitiatedAt
) {
    public PaymentGatewayResponse(
            Integer id,
            String transactionId,
            String idempotencyKey,
            Integer orderId,
            String orderReference,
            String customerId,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            String status,
            String failureReason,
            String providerName,
            LocalDateTime createdDate,
            LocalDateTime refundedAt
    ) {
        this(id, transactionId, idempotencyKey, orderId, orderReference, customerId, amount,
                paymentMethod, status, failureReason, providerName, createdDate, refundedAt,
                null, null, null, null, null);
    }

    public boolean isSucceeded() {
        return "SUCCEEDED".equalsIgnoreCase(status);
    }

    public boolean isRefunded() {
        return "REFUNDED".equalsIgnoreCase(status);
    }

    public boolean isRefundPendingOrProcessing() {
        return "REFUND_PENDING".equalsIgnoreCase(status) || "REFUND_PROCESSING".equalsIgnoreCase(status);
    }
}
