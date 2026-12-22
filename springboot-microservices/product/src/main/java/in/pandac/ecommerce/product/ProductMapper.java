package in.pandac.ecommerce.product;

import in.pandac.ecommerce.category.Category;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class ProductMapper {

    public Product toProduct(ProductRequest request, Category category) {
        return toProduct(request, category, null);
    }

    public Product toProduct(ProductRequest request, Category category, Category subcategory) {
        LocalDateTime now = LocalDateTime.now();
        double threshold = request.lowStockThreshold() != null ? request.lowStockThreshold() : 10.0;
        boolean active = request.active() == null || request.active();
        boolean featured = Boolean.TRUE.equals(request.featured());
        String sku = (request.sku() != null && !request.sku().isBlank())
                ? request.sku().trim().toUpperCase()
                : "DF-SKU-" + Long.toHexString(System.nanoTime()).toUpperCase();

        return Product.builder()
                .id(request.id())
                .sku(sku)
                .name(request.name().trim())
                .brand(request.brand() != null && !request.brand().isBlank() ? request.brand().trim() : null)
                .description(request.description().trim())
                .availableQuantity(request.availableQuantity())
                .price(request.price())
                .discountPrice(request.discountPrice())
                .specifications(request.specifications() != null && !request.specifications().isBlank() ? request.specifications().trim() : null)
                .featured(featured)
                .salesCount(0L)
                .imageUrl(request.imageUrl() != null && !request.imageUrl().isBlank() ? request.imageUrl().trim() : null)
                .lowStockThreshold(threshold)
                .active(active)
                .createdAt(now)
                .updatedAt(now)
                .category(category)
                .subcategory(subcategory)
                .build();
    }

    public ProductResponse toProductResponse(Product product) {
        return toProductResponse(product, 0.0, 0L);
    }

    public ProductResponse toProductResponse(Product product, double averageRating, long reviewCount) {
        double roundedAvg = Math.round(averageRating * 10.0) / 10.0;
        Category cat = product.getCategory();
        Category sub = product.getSubcategory();
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getAvailableQuantity(),
                product.getPrice(),
                cat != null ? cat.getId() : null,
                cat != null ? cat.getName() : null,
                cat != null ? cat.getDescription() : null,
                product.getImageUrl(),
                product.getLowStockThreshold(),
                product.getAvailableQuantity() <= product.getLowStockThreshold(),
                product.isActive(),
                roundedAvg,
                reviewCount,
                product.getBrand(),
                sub != null ? sub.getId() : null,
                sub != null ? sub.getName() : null,
                product.getDiscountPrice(),
                product.getEffectivePrice(),
                product.getSpecifications(),
                product.isFeatured(),
                product.getSalesCount()
        );
    }

    public ProductPurchaseResponse toproductPurchaseResponse(Product product, double quantity) {
        return new ProductPurchaseResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getEffectivePrice(),
                quantity
        );
    }
}
