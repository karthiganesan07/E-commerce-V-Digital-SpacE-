package in.pandac.ecommerce.coupon;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

public final class CouponDtos {

    private CouponDtos() {}

    public record CouponValidateRequest(
            String code,
            BigDecimal subtotal
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CouponValidationResponse(
            boolean valid,
            String code,
            String discountType,
            BigDecimal discountAmount,
            BigDecimal finalTotal,
            String message
    ) {}
}
