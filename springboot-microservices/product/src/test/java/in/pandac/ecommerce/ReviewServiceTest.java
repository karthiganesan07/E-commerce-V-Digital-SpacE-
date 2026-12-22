package in.pandac.ecommerce;

import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.product.Product;
import in.pandac.ecommerce.product.ProductRepository;
import in.pandac.ecommerce.review.ProductReview;
import in.pandac.ecommerce.review.ProductReviewRepository;
import in.pandac.ecommerce.review.ReviewDtos.ReviewRequest;
import in.pandac.ecommerce.review.ReviewService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private ProductReviewRepository reviewRepository;
    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private ReviewService service;

    @Test
    void duplicateReviewBySameCustomer_throwsConflict() {
        var prod = Product.builder().id(1).name("KB").active(true).build();
        when(productRepository.findById(1)).thenReturn(Optional.of(prod));
        when(reviewRepository.existsByProductIdAndCustomerId(1, "u1")).thenReturn(true);

        assertThatThrownBy(() -> service.createReview(1, "u1", "u1@example.com", new ReviewRequest(5, "Great", "Loved it", null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void editAnotherUsersReview_throwsForbidden() {
        var prod = Product.builder().id(1).name("KB").build();
        var rev = ProductReview.builder().id(5).product(prod).customerId("owner-1").rating(4).comment("Nice").build();
        when(reviewRepository.findByIdAndProductId(5, 1)).thenReturn(Optional.of(rev));

        assertThatThrownBy(() -> service.updateReview(1, 5, "other-user", "CUSTOMER", new ReviewRequest(1, "Hijack", "Bad", null)))
                .isInstanceOf(ForbiddenException.class);
    }
}
