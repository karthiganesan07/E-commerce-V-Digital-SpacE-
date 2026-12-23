package in.pandac.ecommerce.notification;

import in.pandac.ecommerce.payment.PaymentMethod;

import java.math.BigDecimal;

public record PaymentNotificationRequest(
        String orderReference,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        String customerFirstname,
        String customerLastname,
        String customerEmail,
        Integer orderId,
        String customerId,
        String paymentStatus,
        String failureReason,
        String transactionId,
        String refundId,
        String refundDate
) {
    public PaymentNotificationRequest(
            String orderReference,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            String customerFirstname,
            String customerLastname,
            String customerEmail,
            Integer orderId,
            String customerId,
            String paymentStatus,
            String failureReason,
            String transactionId
    ) {
        this(orderReference, amount, paymentMethod, customerFirstname, customerLastname, customerEmail,
                orderId, customerId, paymentStatus, failureReason, transactionId, null, null);
    }
}
