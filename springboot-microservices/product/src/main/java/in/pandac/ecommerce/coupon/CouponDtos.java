package in.pandac.ecommerce.coupon;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class CouponDtos {

    private CouponDtos() {}

    public record CouponRequest(
            @NotBlank(message = "Coupon code is required")
            String code,
            @NotNull(message = "Discount type is required")
            DiscountType discountType,
            @NotNull(message = "Discount value is required")
            @Positive(message = "Discount value must be positive")
            BigDecimal discountValue,
            @PositiveOrZero(message = "Minimum order amount must be zero or positive")
            BigDecimal minOrderAmount,
            @Positive(message = "Max discount must be positive")
            BigDecimal maxDiscount,
            LocalDateTime validFrom,
            LocalDateTime validTo,
            @Positive(message = "Usage limit must be positive")
            Integer usageLimit,
            Boolean active
    ) {}

    public record CouponResponse(
            Integer id,
            String code,
            DiscountType discountType,
            BigDecimal discountValue,
            BigDecimal minOrderAmount,
            BigDecimal maxDiscount,
            LocalDateTime validFrom,
            LocalDateTime validTo,
            Integer usageLimit,
            int usedCount,
            boolean active,
            LocalDateTime createdAt
    ) {}

    public record CouponValidateRequest(
            @NotBlank(message = "Coupon code is required")
            String code,
            @NotNull(message = "Subtotal is required")
            @Positive(message = "Subtotal must be positive")
            BigDecimal subtotal
    ) {}

    public record CouponValidationResponse(
            boolean valid,
            String code,
            DiscountType discountType,
            BigDecimal discountAmount,
            BigDecimal finalTotal,
            String message
    ) {}
}
