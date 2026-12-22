package in.pandac.ecommerce.review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Integer> {

    List<ProductReview> findAllByProductIdAndStatusOrderByCreatedAtDesc(Integer productId, ReviewStatus status);

    List<ProductReview> findAllByOrderByCreatedAtDesc();

    Optional<ProductReview> findByIdAndProductId(Integer id, Integer productId);

    boolean existsByProductIdAndCustomerId(Integer productId, String customerId);

    @Query("SELECT r.product.id, COALESCE(AVG(r.rating), 0), COUNT(r.id) " +
           "FROM ProductReview r WHERE r.status = 'VISIBLE' AND r.product.id IN :productIds GROUP BY r.product.id")
    List<Object[]> summarizeRatingsForProducts(@Param("productIds") List<Integer> productIds);

    @Query("SELECT COALESCE(AVG(r.rating), 0), COUNT(r.id) FROM ProductReview r WHERE r.product.id = :productId AND r.status = 'VISIBLE'")
    Object[] summarizeRatingForProduct(@Param("productId") Integer productId);
}
