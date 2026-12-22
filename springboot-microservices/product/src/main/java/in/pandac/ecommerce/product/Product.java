package in.pandac.ecommerce.product;

import in.pandac.ecommerce.category.Category;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Getter
@Setter
@Entity
public class Product {

    @Id
    @GeneratedValue
    private Integer id;

    @Column(nullable = false, unique = true, length = 64)
    private String sku;

    private String name;

    @Column(length = 120)
    private String brand;

    @Column(length = 1000)
    private String description;
    private double availableQuantity;
    private BigDecimal price;

    @Column(name = "image_url", length = 512)
    private String imageUrl;

    @Column(name = "low_stock_threshold", nullable = false)
    @Builder.Default
    private double lowStockThreshold = 10.0;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @ManyToOne
    @JoinColumn(name = "category_id")
    private Category category;
    @ManyToOne
    @JoinColumn(name = "subcategory_id")
    private Category subcategory;
    private BigDecimal discountPrice;
    @Column(columnDefinition = "text")
    private String specifications;
    @Builder.Default
    private boolean featured = false;
    @Builder.Default
    private long salesCount = 0L;

    public BigDecimal getEffectivePrice() {
        if (discountPrice != null
                && discountPrice.compareTo(BigDecimal.ZERO) > 0
                && price != null
                && discountPrice.compareTo(price) < 0) {
            return discountPrice;
        }
        return price;
    }
}
