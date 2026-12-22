package in.pandac.ecommerce.review;

import in.pandac.ecommerce.review.ReviewDtos.ReviewRequest;
import in.pandac.ecommerce.review.ReviewDtos.ReviewResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/products/{productId}/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService service;

    @GetMapping
    public ResponseEntity<List<ReviewResponse>> getProductReviews(@PathVariable Integer productId) {
        return ResponseEntity.ok(service.getVisibleReviews(productId));
    }

    @PostMapping
    public ResponseEntity<ReviewResponse> create(
            @PathVariable Integer productId,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestBody @Valid ReviewRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createReview(productId, userId, userEmail, request));
    }

    @PutMapping("/{reviewId}")
    public ResponseEntity<ReviewResponse> update(
            @PathVariable Integer productId,
            @PathVariable Integer reviewId,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestBody @Valid ReviewRequest request
    ) {
        return ResponseEntity.ok(service.updateReview(productId, reviewId, userId, userRole, request));
    }

    @DeleteMapping("/{reviewId}")
    public ResponseEntity<Void> delete(
            @PathVariable Integer productId,
            @PathVariable Integer reviewId,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        service.deleteReview(productId, reviewId, userId, userRole);
        return ResponseEntity.noContent().build();
    }
}
