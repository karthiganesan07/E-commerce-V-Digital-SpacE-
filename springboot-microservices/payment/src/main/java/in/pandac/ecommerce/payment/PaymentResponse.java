package in.pandac.ecommerce.payment;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(
        Integer id,
        String transactionId,
        String idempotencyKey,
        Integer orderId,
        String orderReference,
        String customerId,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus status,
        String failureReason,
        String providerName,
        LocalDateTime createdDate,
        LocalDateTime refundedAt,
        String currency,
        String razorpayOrderId,
        String razorpayPaymentId,
        String refundId,
        BigDecimal refundAmount,
        String refundStatus,
        String refundError,
        LocalDateTime refundInitiatedAt,
        LocalDateTime collectedAt,
        String collectedBy,
        String collectionReference
) {
    public PaymentResponse(
            Integer id,
            String transactionId,
            String idempotencyKey,
            Integer orderId,
            String orderReference,
            String customerId,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            PaymentStatus status,
            String failureReason,
            String providerName,
            LocalDateTime createdDate,
            LocalDateTime refundedAt
    ) {
        this(id, transactionId, idempotencyKey, orderId, orderReference, customerId, amount,
                paymentMethod, status, failureReason, providerName, createdDate, refundedAt,
                "INR", null, null, null, null, null, null, null, null, null, null);
    }

    public PaymentResponse(
            Integer id,
            String transactionId,
            String idempotencyKey,
            Integer orderId,
            String orderReference,
            String customerId,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            PaymentStatus status,
            String failureReason,
            String providerName,
            LocalDateTime createdDate,
            LocalDateTime refundedAt,
            String currency,
            String razorpayOrderId,
            String razorpayPaymentId
    ) {
        this(id, transactionId, idempotencyKey, orderId, orderReference, customerId, amount,
                paymentMethod, status, failureReason, providerName, createdDate, refundedAt,
                currency, razorpayOrderId, razorpayPaymentId, null, null, null, null, null, null, null, null);
    }

    public PaymentResponse(
            Integer id,
            String transactionId,
            String idempotencyKey,
            Integer orderId,
            String orderReference,
            String customerId,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            PaymentStatus status,
            String failureReason,
            String providerName,
            LocalDateTime createdDate,
            LocalDateTime refundedAt,
            String currency,
            String razorpayOrderId,
            String razorpayPaymentId,
            String refundId,
            BigDecimal refundAmount,
            String refundStatus,
            String refundError,
            LocalDateTime refundInitiatedAt
    ) {
        this(id, transactionId, idempotencyKey, orderId, orderReference, customerId, amount,
                paymentMethod, status, failureReason, providerName, createdDate, refundedAt,
                currency, razorpayOrderId, razorpayPaymentId, refundId, refundAmount,
                refundStatus, refundError, refundInitiatedAt, null, null, null);
    }
}
