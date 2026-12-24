package in.pandac.ecommerce.product;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Integer>, JpaSpecificationExecutor<Product> {

    List<Product> findAllByIdInOrderById(List<Integer> ids);

    @Query(
            value = """
                    SELECT p.id
                    FROM public.product p
                    WHERE p.search_vector @@ websearch_to_tsquery('english', :queryText)
                    ORDER BY ts_rank_cd(p.search_vector, websearch_to_tsquery('english', :queryText)) DESC,
                             p.sales_count DESC,
                             p.id ASC
                    """,
            nativeQuery = true
    )
    List<Integer> searchFullTextIds(@Param("queryText") String queryText);

    boolean existsBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCaseAndIdNot(String sku, Integer id);

    boolean existsByCategoryId(Integer categoryId);

    @Query("SELECT p FROM Product p WHERE p.active = true AND p.availableQuantity <= p.lowStockThreshold ORDER BY p.availableQuantity ASC, p.id ASC")
    List<Product> findLowStockProducts();

    @Query("SELECT p.category.id, COUNT(p) FROM Product p WHERE p.active = true GROUP BY p.category.id")
    List<Object[]> countActiveByCategory();

    @Query("SELECT p.category.id, s.id, sp.id, COUNT(p) FROM Product p LEFT JOIN p.subcategory s LEFT JOIN s.parent sp WHERE p.active = true GROUP BY p.category.id, s.id, sp.id")
    List<Object[]> countActiveCategoryHierarchy();

    @Query("SELECT COUNT(DISTINCT p) FROM Product p LEFT JOIN p.subcategory s WHERE p.active = true AND (p.category.id = :categoryId OR s.id = :categoryId OR s.parent.id = :categoryId)")
    long countActiveInHierarchy(Integer categoryId);

    boolean existsByCategoryIdOrSubcategoryId(Integer categoryId, Integer subcategoryId);

    long countByCategoryIdAndActiveTrue(Integer categoryId);
}
