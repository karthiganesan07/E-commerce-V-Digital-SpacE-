package in.pandac.ecommerce.wishlist;

import in.pandac.ecommerce.product.ProductResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/wishlist")
@RequiredArgsConstructor
public class WishlistController {

    private final WishlistService service;

    @GetMapping
    public ResponseEntity<List<ProductResponse>> getWishlist(
            @RequestHeader(value = "X-User-Id", required = false) String userId
    ) {
        return ResponseEntity.ok(service.getWishlist(userId));
    }

    @PostMapping("/{productId}")
    public ResponseEntity<ProductResponse> add(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @PathVariable Integer productId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.add(userId, productId));
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<Void> remove(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @PathVariable Integer productId
    ) {
        service.remove(userId, productId);
        return ResponseEntity.noContent().build();
    }
}
