package in.pandac.ecommerce.cart;

import in.pandac.ecommerce.cart.CartDtos.AddCartItemRequest;
import in.pandac.ecommerce.cart.CartDtos.CartResponse;
import in.pandac.ecommerce.cart.CartDtos.MergeCartRequest;
import in.pandac.ecommerce.cart.CartDtos.UpdateCartItemRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @GetMapping
    public ResponseEntity<CartResponse> getCart(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId
    ) {
        return ResponseEntity.ok(cartService.getCart(requesterId));
    }

    @PostMapping("/items")
    public ResponseEntity<CartResponse> addItem(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestBody @Valid AddCartItemRequest request
    ) {
        return ResponseEntity.ok(cartService.addItem(requesterId, request));
    }

    @PutMapping("/items/{productId}")
    public ResponseEntity<CartResponse> updateItemQuantity(
            @PathVariable Integer productId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestBody @Valid UpdateCartItemRequest request
    ) {
        return ResponseEntity.ok(cartService.updateItemQuantity(requesterId, productId, request));
    }

    @DeleteMapping("/items/{productId}")
    public ResponseEntity<CartResponse> removeItem(
            @PathVariable Integer productId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId
    ) {
        return ResponseEntity.ok(cartService.removeItem(requesterId, productId));
    }

    @DeleteMapping
    public ResponseEntity<CartResponse> clearCart(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestParam(defaultValue = "false") boolean includeSaved
    ) {
        return ResponseEntity.ok(cartService.clearCart(requesterId, includeSaved));
    }

    @PostMapping("/items/{productId}/save-for-later")
    public ResponseEntity<CartResponse> saveForLater(
            @PathVariable Integer productId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId
    ) {
        return ResponseEntity.ok(cartService.saveForLater(requesterId, productId));
    }

    @PostMapping("/items/{productId}/move-to-cart")
    public ResponseEntity<CartResponse> moveSavedToCart(
            @PathVariable Integer productId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId
    ) {
        return ResponseEntity.ok(cartService.moveSavedToCart(requesterId, productId));
    }

    @PostMapping("/merge")
    public ResponseEntity<CartResponse> mergeGuestCart(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestBody(required = false) @Valid MergeCartRequest request
    ) {
        return ResponseEntity.ok(cartService.mergeGuestCart(requesterId, request));
    }
}
