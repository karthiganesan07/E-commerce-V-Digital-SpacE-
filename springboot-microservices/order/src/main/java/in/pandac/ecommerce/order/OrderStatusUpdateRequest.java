package in.pandac.ecommerce.order;

import jakarta.validation.constraints.NotNull;

public record OrderStatusUpdateRequest(
        @NotNull(message = "Target order status is required")
        OrderStatus status,
        String reason
) {
}
