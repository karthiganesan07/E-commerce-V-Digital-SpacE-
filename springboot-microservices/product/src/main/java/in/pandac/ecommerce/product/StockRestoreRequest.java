package in.pandac.ecommerce.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record StockRestoreRequest(
        @NotBlank(message = "Order reference is required for idempotent stock restoration")
        String orderReference,
        @NotEmpty(message = "At least one product item is required")
        List<@Valid ProductPurchaseRequest> items
) {
}
