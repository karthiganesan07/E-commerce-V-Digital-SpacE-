package in.pandac.ecommerce.cart;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class CartDtos {

    private CartDtos() {}

    public record AddCartItemRequest(
            @NotNull(message = "Product ID is required.")
            Integer productId,
            @NotNull(message = "Quantity is required.")
            @Min(value = 1, message = "Quantity must be at least 1.")
            @Max(value = 999, message = "Quantity cannot exceed 999.")
            Integer quantity,
            BigDecimal expectedUnitPrice
    ) {}

    public record UpdateCartItemRequest(
            @NotNull(message = "Quantity is required.")
            @Min(value = 0, message = "Quantity cannot be negative.")
            @Max(value = 999, message = "Quantity cannot exceed 999.")
            Integer quantity,
            BigDecimal expectedUnitPrice
    ) {}

    public record MergeCartItemEntry(
            @NotNull(message = "Product ID is required.")
            Integer productId,
            @Min(value = 1, message = "Quantity must be at least 1.")
            @Max(value = 999, message = "Quantity cannot exceed 999.")
            Integer quantity,
            BigDecimal expectedUnitPrice
    ) {}

    public record MergeCartRequest(
            @Valid List<MergeCartItemEntry> items,
            @Valid List<MergeCartItemEntry> savedItems
    ) {}

    public record CartNotice(
            String code,
            Integer productId,
            String productName,
            String message
    ) {}

    public record CartItemResponse(
            Integer productId,
            String sku,
            String name,
            String brand,
            String categoryName,
            String subcategoryName,
            String imageUrl,
            int quantity,
            BigDecimal price,
            BigDecimal discountPrice,
            BigDecimal effectivePrice,
            BigDecimal lineTotal,
            double availableQuantity,
            double lowStockThreshold,
            boolean active,
            boolean inStock,
            boolean stockAdjusted,
            boolean priceChanged,
            BigDecimal previousPrice,
            boolean savedForLater,
            BigDecimal bulkUnitPrice,
            BigDecimal lineBulkSavings,
            String appliedBulkRuleName
    ) {
        public CartItemResponse(
                Integer productId,
                String sku,
                String name,
                String brand,
                String categoryName,
                String subcategoryName,
                String imageUrl,
                int quantity,
                BigDecimal price,
                BigDecimal discountPrice,
                BigDecimal effectivePrice,
                BigDecimal lineTotal,
                double availableQuantity,
                double lowStockThreshold,
                boolean active,
                boolean inStock,
                boolean stockAdjusted,
                boolean priceChanged,
                BigDecimal previousPrice,
                boolean savedForLater
        ) {
            this(productId, sku, name, brand, categoryName, subcategoryName, imageUrl, quantity,
                    price, discountPrice, effectivePrice, lineTotal, availableQuantity, lowStockThreshold,
                    active, inStock, stockAdjusted, priceChanged, previousPrice, savedForLater,
                    effectivePrice, BigDecimal.ZERO, null);
        }
    }

    public record CartResponse(
            Long cartId,
            String customerId,
            String status,
            Long version,
            List<CartItemResponse> items,
            List<CartItemResponse> savedItems,
            List<CartNotice> notices,
            int itemCount,
            BigDecimal subtotal,
            BigDecimal totalSavings,
            BigDecimal estimatedGst,
            BigDecimal freeShippingThreshold,
            BigDecimal freeShippingRemaining,
            boolean freeShippingUnlocked,
            LocalDateTime updatedAt,
            BigDecimal bulkDiscountTotal
    ) {
        public CartResponse(
                Long cartId,
                String customerId,
                String status,
                Long version,
                List<CartItemResponse> items,
                List<CartItemResponse> savedItems,
                List<CartNotice> notices,
                int itemCount,
                BigDecimal subtotal,
                BigDecimal totalSavings,
                BigDecimal estimatedGst,
                BigDecimal freeShippingThreshold,
                BigDecimal freeShippingRemaining,
                boolean freeShippingUnlocked,
                LocalDateTime updatedAt
        ) {
            this(cartId, customerId, status, version, items, savedItems, notices, itemCount,
                    subtotal, totalSavings, estimatedGst, freeShippingThreshold,
                    freeShippingRemaining, freeShippingUnlocked, updatedAt, BigDecimal.ZERO);
        }
    }
}
