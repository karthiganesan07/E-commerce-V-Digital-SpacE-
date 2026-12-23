package in.pandac.ecommerce.cart;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShoppingCartItemRepository extends JpaRepository<ShoppingCartItem, Long> {
    List<ShoppingCartItem> findAllByCartIdOrderByCreatedDateAscIdAsc(Long cartId);
    Optional<ShoppingCartItem> findByCartIdAndProductId(Long cartId, Integer productId);
    void deleteAllByCartIdAndSavedForLater(Long cartId, boolean savedForLater);
    void deleteAllByCartId(Long cartId);
}
