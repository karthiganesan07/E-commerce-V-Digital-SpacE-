package in.pandac.ecommerce.pricing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BulkPricingRuleRepository extends JpaRepository<BulkPricingRule, Long> {

    List<BulkPricingRule> findAllByOrderByActiveDescPriorityDescMinQuantityAscIdAsc();

    List<BulkPricingRule> findAllByActiveTrueOrderByPriorityDescMinQuantityAscIdAsc();

    @Query("""
            SELECT r FROM BulkPricingRule r
            WHERE r.active = true
              AND (r.productId = :productId OR r.categoryId IN :categoryIds)
            ORDER BY r.priority DESC, r.minQuantity DESC, r.id ASC
            """)
    List<BulkPricingRule> findCandidateRules(
            @Param("productId") Integer productId,
            @Param("categoryIds") List<Integer> categoryIds
    );
}
