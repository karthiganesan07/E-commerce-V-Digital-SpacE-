package in.pandac.ecommerce.coupon;

import in.pandac.ecommerce.coupon.CouponDtos.CouponRequest;
import in.pandac.ecommerce.coupon.CouponDtos.CouponResponse;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidateRequest;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidationResponse;
import in.pandac.ecommerce.exception.ConflictException;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CouponService {

    private final CouponRepository repository;

    public List<CouponResponse> findAll() {
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public CouponResponse create(CouponRequest request) {
        String code = request.code().trim().toUpperCase();
        if (repository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Coupon already exists: " + code);
        }
        validateCouponBounds(request);

        Coupon coupon = Coupon.builder()
                .code(code)
                .discountType(request.discountType())
                .discountValue(request.discountValue())
                .minOrderAmount(request.minOrderAmount() != null ? request.minOrderAmount() : BigDecimal.ZERO)
                .maxDiscount(request.maxDiscount())
                .validFrom(request.validFrom())
                .validTo(request.validTo())
                .usageLimit(request.usageLimit())
                .active(request.active() == null || request.active())
                .createdAt(LocalDateTime.now())
                .build();
        return toResponse(repository.save(coupon));
    }

    @Transactional
    public CouponResponse update(Integer id, CouponRequest request) {
        Coupon coupon = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Coupon not found with ID: " + id));
        String code = request.code().trim().toUpperCase();
        if (repository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new ConflictException("Coupon already exists: " + code);
        }
        validateCouponBounds(request);

        coupon.setCode(code);
        coupon.setDiscountType(request.discountType());
        coupon.setDiscountValue(request.discountValue());
        coupon.setMinOrderAmount(request.minOrderAmount() != null ? request.minOrderAmount() : BigDecimal.ZERO);
        coupon.setMaxDiscount(request.maxDiscount());
        coupon.setValidFrom(request.validFrom());
        coupon.setValidTo(request.validTo());
        coupon.setUsageLimit(request.usageLimit());
        if (request.active() != null) {
            coupon.setActive(request.active());
        }
        return toResponse(repository.save(coupon));
    }

    @Transactional
    public void delete(Integer id) {
        if (!repository.existsById(id)) {
            throw new EntityNotFoundException("Coupon not found with ID: " + id);
        }
        repository.deleteById(id);
    }

    public CouponValidationResponse validate(CouponValidateRequest request) {
        Coupon coupon = findUsableCoupon(request.code(), request.subtotal());
        BigDecimal discount = computeDiscount(coupon, request.subtotal());
        BigDecimal finalTotal = request.subtotal().subtract(discount).max(BigDecimal.ZERO);
        return new CouponValidationResponse(
                true,
                coupon.getCode(),
                coupon.getDiscountType(),
                discount,
                finalTotal,
                "Coupon applied: " + coupon.getCode()
        );
    }

    @Transactional
    public CouponValidationResponse redeem(CouponValidateRequest request) {
        Coupon coupon = findUsableCoupon(request.code(), request.subtotal());
        BigDecimal discount = computeDiscount(coupon, request.subtotal());
        BigDecimal finalTotal = request.subtotal().subtract(discount).max(BigDecimal.ZERO);
        coupon.setUsedCount(coupon.getUsedCount() + 1);
        repository.save(coupon);
        return new CouponValidationResponse(
                true,
                coupon.getCode(),
                coupon.getDiscountType(),
                discount,
                finalTotal,
                "Coupon redeemed: " + coupon.getCode()
        );
    }

    private Coupon findUsableCoupon(String rawCode, BigDecimal subtotal) {
        String code = rawCode.trim().toUpperCase();
        Coupon coupon = repository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new EntityNotFoundException("Invalid coupon code: " + code));

        LocalDateTime now = LocalDateTime.now();
        if (!coupon.isActive()) {
            throw new IllegalArgumentException("Coupon " + code + " is inactive.");
        }
        if (coupon.getValidFrom() != null && now.isBefore(coupon.getValidFrom())) {
            throw new IllegalArgumentException("Coupon " + code + " is not active yet.");
        }
        if (coupon.getValidTo() != null && now.isAfter(coupon.getValidTo())) {
            throw new IllegalArgumentException("Coupon " + code + " has expired.");
        }
        if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
            throw new IllegalArgumentException("Coupon " + code + " has reached its usage limit.");
        }
        if (subtotal.compareTo(coupon.getMinOrderAmount()) < 0) {
            throw new IllegalArgumentException(
                    "Minimum order amount for " + code + " is " + coupon.getMinOrderAmount()
            );
        }
        return coupon;
    }

    private BigDecimal computeDiscount(Coupon coupon, BigDecimal subtotal) {
        BigDecimal rawDiscount;
        if (coupon.getDiscountType() == DiscountType.PERCENTAGE) {
            rawDiscount = subtotal.multiply(coupon.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            if (coupon.getMaxDiscount() != null && rawDiscount.compareTo(coupon.getMaxDiscount()) > 0) {
                rawDiscount = coupon.getMaxDiscount();
            }
        } else {
            rawDiscount = coupon.getDiscountValue();
        }
        return rawDiscount.min(subtotal).setScale(2, RoundingMode.HALF_UP);
    }

    private void validateCouponBounds(CouponRequest request) {
        if (request.discountType() == DiscountType.PERCENTAGE
                && request.discountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Percentage discount cannot exceed 100%.");
        }
        if (request.validFrom() != null && request.validTo() != null
                && request.validTo().isBefore(request.validFrom())) {
            throw new IllegalArgumentException("Coupon end date must be after start date.");
        }
    }

    private CouponResponse toResponse(Coupon c) {
        return new CouponResponse(
                c.getId(),
                c.getCode(),
                c.getDiscountType(),
                c.getDiscountValue(),
                c.getMinOrderAmount(),
                c.getMaxDiscount(),
                c.getValidFrom(),
                c.getValidTo(),
                c.getUsageLimit(),
                c.getUsedCount(),
                c.isActive(),
                c.getCreatedAt()
        );
    }
}
