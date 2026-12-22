package in.pandac.ecommerce.product;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record ProductRequest(
        Integer id,
        String sku,
        @NotNull(message = "Product name is required")
        String name,
        @NotNull(message = "Product description is required")
        String description,
        @PositiveOrZero(message = "Available quantity must be zero or positive")
        double availableQuantity,
        @Positive(message = "Price should be positive")
        BigDecimal price,
        @NotNull(message = "Product category is required")
        Integer categoryId,
        String imageUrl,
        Double lowStockThreshold,
        Boolean active,
        String brand,
        Integer subcategoryId,
        BigDecimal discountPrice,
        String specifications,
        Boolean featured
) {
    public ProductRequest(
            Integer id,
            String sku,
            String name,
            String description,
            double availableQuantity,
            BigDecimal price,
            Integer categoryId,
            String imageUrl,
            Double lowStockThreshold,
            Boolean active,
            String brand
    ) {
        this(id, sku, name, description, availableQuantity, price, categoryId, imageUrl, lowStockThreshold, active, brand, null, null, null, null);
    }
}
