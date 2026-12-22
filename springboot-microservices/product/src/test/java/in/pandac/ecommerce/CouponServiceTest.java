package in.pandac.ecommerce;

import in.pandac.ecommerce.coupon.Coupon;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidateRequest;
import in.pandac.ecommerce.coupon.CouponRepository;
import in.pandac.ecommerce.coupon.CouponService;
import in.pandac.ecommerce.coupon.DiscountType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {

    @Mock
    private CouponRepository repository;

    @InjectMocks
    private CouponService service;

    @Test
    void validatePercentageCoupon_capsAtMaxDiscount() {
        var coupon = Coupon.builder()
                .code("WELCOME10")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(BigDecimal.valueOf(10))
                .minOrderAmount(BigDecimal.valueOf(25))
                .maxDiscount(BigDecimal.valueOf(50))
                .active(true)
                .build();
        when(repository.findByCodeIgnoreCase("WELCOME10")).thenReturn(Optional.of(coupon));

        var resp = service.validate(new CouponValidateRequest("welcome10", BigDecimal.valueOf(800)));

        assertThat(resp.valid()).isTrue();
        assertThat(resp.discountAmount()).isEqualByComparingTo("50.00");
        assertThat(resp.finalTotal()).isEqualByComparingTo("750.00");
    }

    @Test
    void validateBelowMinimum_throwsIllegalArgument() {
        var coupon = Coupon.builder()
                .code("DESK25")
                .discountType(DiscountType.FIXED)
                .discountValue(BigDecimal.valueOf(25))
                .minOrderAmount(BigDecimal.valueOf(150))
                .active(true)
                .build();
        when(repository.findByCodeIgnoreCase("DESK25")).thenReturn(Optional.of(coupon));

        assertThatThrownBy(() -> service.validate(new CouponValidateRequest("DESK25", BigDecimal.valueOf(99))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("150");
    }
}
