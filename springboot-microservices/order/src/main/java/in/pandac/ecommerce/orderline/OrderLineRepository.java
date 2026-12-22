package in.pandac.ecommerce.orderline;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface OrderLineRepository extends JpaRepository<OrderLine, Integer> {

    List<OrderLine> findAllByOrderId(Integer orderId);

    List<OrderLine> findAllByOrderIdIn(Collection<Integer> orderIds);
}
