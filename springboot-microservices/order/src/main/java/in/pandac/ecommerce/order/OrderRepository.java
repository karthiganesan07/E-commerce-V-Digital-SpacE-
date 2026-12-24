package in.pandac.ecommerce.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Integer> {

    Optional<Order> findByIdempotencyKey(String idempotencyKey);

    Optional<Order> findByReference(String reference);

    List<Order> findAllByCustomerIdOrderByCreatedDateDesc(String customerId);

    List<Order> findAllByOrderByCreatedDateDesc();

    List<Order> findAllByStatusOrderByCreatedDateDesc(OrderStatus status);

    long countByCustomerIdAndPaymentMethodAndCodCollectedAtIsNullAndStatusNotIn(
            String customerId,
            PaymentMethod paymentMethod,
            Collection<OrderStatus> excludedStatuses
    );
}
