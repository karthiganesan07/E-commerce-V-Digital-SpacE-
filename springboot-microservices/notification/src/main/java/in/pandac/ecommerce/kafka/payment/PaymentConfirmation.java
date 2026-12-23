package in.pandac.ecommerce.kafka.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentConfirmation(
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
    public PaymentConfirmation(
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

    public PaymentConfirmation(
            String orderReference,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            String customerFirstname,
            String customerLastname,
            String customerEmail
    ) {
        this(orderReference, amount, paymentMethod, customerFirstname, customerLastname, customerEmail,
                null, null, "SUCCEEDED", null, null, null, null);
    }
}
