package in.pandac.ecommerce.wishlist;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WishlistRepository extends JpaRepository<WishlistItem, Integer> {

    List<WishlistItem> findAllByCustomerIdOrderByCreatedAtDesc(String customerId);

    Optional<WishlistItem> findByCustomerIdAndProductId(String customerId, Integer productId);

    boolean existsByCustomerIdAndProductId(String customerId, Integer productId);
}
