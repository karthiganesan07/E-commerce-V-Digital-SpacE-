package in.pandac.ecommerce.coupon;

import in.pandac.ecommerce.coupon.CouponDtos.CouponRequest;
import in.pandac.ecommerce.coupon.CouponDtos.CouponResponse;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidateRequest;
import in.pandac.ecommerce.coupon.CouponDtos.CouponValidationResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService service;

    @GetMapping
    public ResponseEntity<List<CouponResponse>> findAll() {
        return ResponseEntity.ok(service.findAll());
    }

    @PostMapping
    public ResponseEntity<CouponResponse> create(@RequestBody @Valid CouponRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CouponResponse> update(
            @PathVariable Integer id,
            @RequestBody @Valid CouponRequest request
    ) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Integer id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/validate")
    public ResponseEntity<CouponValidationResponse> validate(
            @RequestBody @Valid CouponValidateRequest request
    ) {
        return ResponseEntity.ok(service.validate(request));
    }

    @PostMapping("/redeem")
    public ResponseEntity<CouponValidationResponse> redeem(
            @RequestBody @Valid CouponValidateRequest request
    ) {
        return ResponseEntity.ok(service.redeem(request));
    }
}
