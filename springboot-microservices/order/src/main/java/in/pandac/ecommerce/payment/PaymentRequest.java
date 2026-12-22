package in.pandac.ecommerce.payment;

import in.pandac.ecommerce.customer.CustomerResponse;
import in.pandac.ecommerce.order.PaymentMethod;

import java.math.BigDecimal;

public record PaymentRequest(
        BigDecimal amount,
        PaymentMethod paymentMethod,
        Integer orderId,
        String orderReference,
        CustomerResponse customer,
        String idempotencyKey,
        Boolean simulateFailure
) {
    public PaymentRequest(
            BigDecimal amount,
            PaymentMethod paymentMethod,
            Integer orderId,
            String orderReference,
            CustomerResponse customer
    ) {
        this(amount, paymentMethod, orderId, orderReference, customer, null, false);
    }
}
