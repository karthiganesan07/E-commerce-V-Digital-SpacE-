package in.pandac.ecommerce.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PaymentRequest(
        Integer id,
        @NotNull(message = "Amount is required")
        @Positive(message = "Amount must be positive")
        BigDecimal amount,
        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod,
        @NotNull(message = "Order ID is required")
        Integer orderId,
        String orderReference,
        @NotNull(message = "Customer details are required")
        @Valid
        Customer customer,
        String idempotencyKey,
        Boolean simulateFailure
) {
}
