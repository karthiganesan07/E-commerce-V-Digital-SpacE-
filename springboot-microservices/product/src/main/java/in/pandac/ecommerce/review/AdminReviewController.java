package in.pandac.ecommerce.review;

import in.pandac.ecommerce.review.ReviewDtos.ReviewModerationRequest;
import in.pandac.ecommerce.review.ReviewDtos.ReviewResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/reviews")
@RequiredArgsConstructor
public class AdminReviewController {

    private final ReviewService service;

    @GetMapping
    public ResponseEntity<List<ReviewResponse>> findAll() {
        return ResponseEntity.ok(service.getAllReviewsForAdmin());
    }

    @PatchMapping("/{reviewId}/moderate")
    public ResponseEntity<ReviewResponse> moderate(
            @PathVariable Integer reviewId,
            @RequestBody @Valid ReviewModerationRequest request
    ) {
        return ResponseEntity.ok(service.moderate(reviewId, request));
    }
}
