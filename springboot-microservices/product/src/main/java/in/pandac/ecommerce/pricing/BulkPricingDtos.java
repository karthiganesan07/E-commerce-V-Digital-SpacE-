package in.pandac.ecommerce.pricing;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class BulkPricingDtos {

    private BulkPricingDtos() {}

    public record BulkPricingRuleRequest(
            @NotBlank(message = "Rule name is required")
            @Size(max = 120, message = "Rule name must not exceed 120 characters")
            String name,
            Integer productId,
            Integer categoryId,
            @NotNull(message = "Minimum quantity is required")
            @Min(value = 2, message = "Minimum quantity must be at least 2")
            Integer minQuantity,
            Integer maxQuantity,
            @NotNull(message = "Discount type is required")
            BulkDiscountType discountType,
            @NotNull(message = "Discount value is required")
            @DecimalMin(value = "0.01", message = "Discount value must be greater than zero")
            BigDecimal discountValue,
            LocalDateTime validFrom,
            LocalDateTime validTo,
            Integer priority,
            Boolean active
    ) {}

    public record BulkPricingRuleResponse(
            Long id,
            String name,
            Integer productId,
            String productName,
            Integer categoryId,
            String categoryName,
            Integer minQuantity,
            Integer maxQuantity,
            BulkDiscountType discountType,
            BigDecimal discountValue,
            LocalDateTime validFrom,
            LocalDateTime validTo,
            Integer priority,
            boolean active,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {}

    public record ProductBulkTierPreview(
            Long ruleId,
            String ruleName,
            Integer minQuantity,
            Integer maxQuantity,
            BulkDiscountType discountType,
            BigDecimal discountValue,
            BigDecimal unitPrice,
            BigDecimal savingsPerUnit,
            int discountPercent
    ) {}

    public record BulkQuoteItemRequest(
            @NotNull Integer productId,
            @NotNull @Min(1) Integer quantity
    ) {}

    public record BulkQuoteRequest(
            @NotNull List<BulkQuoteItemRequest> items
    ) {}

    public record BulkQuoteLineResponse(
            Integer productId,
            int quantity,
            BigDecimal baseUnitPrice,
            BigDecimal bulkUnitPrice,
            BigDecimal unitDiscount,
            BigDecimal lineTotal,
            BigDecimal lineBulkSavings,
            Long appliedRuleId,
            String appliedRuleName
    ) {}

    public record BulkQuoteResponse(
            BigDecimal baseSubtotal,
            BigDecimal bulkDiscountTotal,
            BigDecimal subtotalAfterBulk,
            List<BulkQuoteLineResponse> lines
    ) {}
}
