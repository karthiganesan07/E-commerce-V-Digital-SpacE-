package in.pandac.ecommerce.product;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductCatalogResponse(
        Integer id,
        String sku,
        String name,
        String description,
        double availableQuantity,
        BigDecimal price,
        Integer categoryId,
        String categoryName,
        String imageUrl,
        boolean active,
        String brand,
        String subcategoryName,
        BigDecimal discountPrice,
        BigDecimal effectivePrice,
        Double lowStockThreshold,
        String specifications
) {
    public ProductCatalogResponse(
            Integer id,
            String sku,
            String name,
            String description,
            double availableQuantity,
            BigDecimal price,
            Integer categoryId,
            String categoryName,
            String imageUrl,
            boolean active
    ) {
        this(id, sku, name, description, availableQuantity, price, categoryId, categoryName, imageUrl, active,
                null, null, null, price, 10.0, null);
    }

    public BigDecimal resolvedEffectivePrice() {
        if (effectivePrice != null && effectivePrice.compareTo(BigDecimal.ZERO) > 0) {
            return effectivePrice;
        }
        if (discountPrice != null && discountPrice.compareTo(BigDecimal.ZERO) > 0
                && (price == null || discountPrice.compareTo(price) < 0)) {
            return discountPrice;
        }
        return price != null ? price : BigDecimal.ZERO;
    }

    public double resolvedLowStockThreshold() {
        return lowStockThreshold != null ? lowStockThreshold : 10.0;
    }
}
