package in.pandac.ecommerce.restock;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RestockSubscriptionRepository extends JpaRepository<RestockSubscription, Long> {

    Optional<RestockSubscription> findByCustomerIdAndProductId(String customerId, Integer productId);

    List<RestockSubscription> findAllByCustomerIdAndStatusNotOrderByUpdatedAtDesc(
            String customerId,
            RestockSubscriptionStatus excludedStatus
    );

    List<RestockSubscription> findAllByProductIdAndStatus(Integer productId, RestockSubscriptionStatus status);
}
