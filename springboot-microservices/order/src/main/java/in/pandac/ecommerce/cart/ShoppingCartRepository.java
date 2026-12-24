package in.pandac.ecommerce.cart;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ShoppingCartRepository extends JpaRepository<ShoppingCart, Long> {
    Optional<ShoppingCart> findByCustomerIdAndStatus(String customerId, ShoppingCartStatus status);

    @Modifying
    @Query(value = """
            INSERT INTO public.shopping_cart (customer_id, status, version, created_date, last_modified_date)
            VALUES (:customerId, 'ACTIVE', 0, now(), now())
            ON CONFLICT (customer_id) WHERE status = 'ACTIVE' DO NOTHING
            """, nativeQuery = true)
    int insertActiveCartIfAbsent(@Param("customerId") String customerId);
}
