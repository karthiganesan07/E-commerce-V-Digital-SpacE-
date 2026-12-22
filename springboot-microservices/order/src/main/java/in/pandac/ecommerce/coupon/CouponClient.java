package in.pandac.ecommerce.coupon;

import in.pandac.ecommerce.coupon.CouponDtos.CouponValidateRequest;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidationResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "product-service",
        contextId = "couponClient",
        url = "${application.config.coupon-url:http://localhost:8050/api/v1/coupons}"
)
public interface CouponClient {

    @PostMapping("/redeem")
    CouponValidationResponse redeem(@RequestBody CouponValidateRequest request);
}
