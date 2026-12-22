package in.pandac.ecommerce.review;

import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.product.Product;
import in.pandac.ecommerce.product.ProductRepository;
import in.pandac.ecommerce.review.ReviewDtos.ReviewModerationRequest;
import in.pandac.ecommerce.review.ReviewDtos.ReviewRequest;
import in.pandac.ecommerce.review.ReviewDtos.ReviewResponse;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ProductReviewRepository reviewRepository;
    private final ProductRepository productRepository;

    public List<ReviewResponse> getVisibleReviews(Integer productId) {
        if (!productRepository.existsById(productId)) {
            throw new EntityNotFoundException("Product not found with ID: " + productId);
        }
        return reviewRepository.findAllByProductIdAndStatusOrderByCreatedAtDesc(productId, ReviewStatus.VISIBLE)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public List<ReviewResponse> getAllReviewsForAdmin() {
        return reviewRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ReviewResponse createReview(
            Integer productId,
            String customerId,
            String userEmail,
            ReviewRequest request
    ) {
        requireUser(customerId);
        Product product = productRepository.findById(productId)
                .filter(Product::isActive)
                .orElseThrow(() -> new EntityNotFoundException("Product not found with ID: " + productId));

        if (reviewRepository.existsByProductIdAndCustomerId(productId, customerId)) {
            throw new ConflictException("You have already reviewed this product.");
        }

        String displayName = (request.authorName() != null && !request.authorName().isBlank())
                ? request.authorName().trim()
                : deriveDisplayName(userEmail);

        LocalDateTime now = LocalDateTime.now();
        ProductReview review = ProductReview.builder()
                .product(product)
                .customerId(customerId)
                .customerName(displayName)
                .rating(request.rating())
                .title(request.title() != null ? request.title().trim() : null)
                .comment(request.comment().trim())
                .status(ReviewStatus.VISIBLE)
                .verifiedPurchase(false)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toResponse(reviewRepository.save(review));
    }

    @Transactional
    public ReviewResponse updateReview(
            Integer productId,
            Integer reviewId,
            String customerId,
            String userRole,
            ReviewRequest request
    ) {
        requireUser(customerId);
        ProductReview review = reviewRepository.findByIdAndProductId(reviewId, productId)
                .orElseThrow(() -> new EntityNotFoundException("Review not found with ID: " + reviewId));

        if (!review.getCustomerId().equals(customerId) && !"ADMIN".equalsIgnoreCase(userRole)) {
            throw new ForbiddenException("You can only edit your own reviews.");
        }

        review.setRating(request.rating());
        review.setTitle(request.title() != null ? request.title().trim() : null);
        review.setComment(request.comment().trim());
        review.setUpdatedAt(LocalDateTime.now());
        return toResponse(reviewRepository.save(review));
    }

    @Transactional
    public void deleteReview(
            Integer productId,
            Integer reviewId,
            String customerId,
            String userRole
    ) {
        requireUser(customerId);
        ProductReview review = reviewRepository.findByIdAndProductId(reviewId, productId)
                .orElseThrow(() -> new EntityNotFoundException("Review not found with ID: " + reviewId));

        if (!review.getCustomerId().equals(customerId) && !"ADMIN".equalsIgnoreCase(userRole)) {
            throw new ForbiddenException("You can only delete your own reviews.");
        }
        reviewRepository.delete(review);
    }

    @Transactional
    public ReviewResponse moderate(Integer reviewId, ReviewModerationRequest request) {
        ProductReview review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new EntityNotFoundException("Review not found with ID: " + reviewId));
        review.setStatus(request.status());
        review.setUpdatedAt(LocalDateTime.now());
        return toResponse(reviewRepository.save(review));
    }

    private ReviewResponse toResponse(ProductReview r) {
        return new ReviewResponse(
                r.getId(),
                r.getProduct().getId(),
                r.getProduct().getName(),
                r.getCustomerId(),
                r.getCustomerName(),
                r.getRating(),
                r.getTitle(),
                r.getComment(),
                r.getStatus(),
                r.isVerifiedPurchase(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private void requireUser(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            throw new UnauthorizedException("Authentication required.");
        }
    }

    private String deriveDisplayName(String email) {
        if (email == null || !email.contains("@")) return "Verified Shopper";
        return email.substring(0, email.indexOf('@'));
    }
}
