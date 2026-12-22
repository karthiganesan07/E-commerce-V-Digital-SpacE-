package in.pandac.ecommerce.product;

import java.math.BigDecimal;

public record ProductResponse(
        Integer id,
        String sku,
        String name,
        String description,
        double availableQuantity,
        BigDecimal price,
        Integer categoryId,
        String categoryName,
        String categoryDescription,
        String imageUrl,
        double lowStockThreshold,
        boolean lowStock,
        boolean active,
        double averageRating,
        long reviewCount,
        String brand,
        Integer subcategoryId,
        String subcategoryName,
        BigDecimal discountPrice,
        BigDecimal effectivePrice,
        String specifications,
        boolean featured,
        long salesCount
) {
    public ProductResponse(
            Integer id,
            String sku,
            String name,
            String description,
            double availableQuantity,
            BigDecimal price,
            Integer categoryId,
            String categoryName,
            String categoryDescription,
            String imageUrl,
            double lowStockThreshold,
            boolean lowStock,
            boolean active,
            double averageRating,
            long reviewCount,
            String brand
    ) {
        this(id, sku, name, description, availableQuantity, price, categoryId, categoryName, categoryDescription,
                imageUrl, lowStockThreshold, lowStock, active, averageRating, reviewCount, brand,
                null, null, null, price, null, false, 0L);
    }
}
