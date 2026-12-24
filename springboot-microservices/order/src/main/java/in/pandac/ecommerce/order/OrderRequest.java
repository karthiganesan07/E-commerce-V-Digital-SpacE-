package in.pandac.ecommerce.order;

import in.pandac.ecommerce.product.PurchaseRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.List;

public record OrderRequest(
        Integer id,
        String reference,
        @Positive(message = "Order amount should be positive")
        BigDecimal amount,
        @NotNull(message = "Payment method should be precised")
        PaymentMethod paymentMethod,
        String customerId,
        @NotEmpty(message = "You should at least purchase one product")
        List<@Valid PurchaseRequest> products,
        String couponCode,
        ShippingAddress shippingAddress,
        Boolean simulateFailure,
        String idempotencyKey,
        Boolean codConfirmed
) {
    public OrderRequest(
            Integer id,
            String reference,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            String customerId,
            List<PurchaseRequest> products,
            String couponCode,
            ShippingAddress shippingAddress,
            Boolean simulateFailure,
            String idempotencyKey
    ) {
        this(id, reference, amount, paymentMethod, customerId, products, couponCode,
                shippingAddress, simulateFailure, idempotencyKey, false);
    }
}
