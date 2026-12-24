package in.pandac.ecommerce.returns;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {

    Optional<ReturnRequest> findByIdempotencyKey(String idempotencyKey);

    Optional<ReturnRequest> findByRmaNumberIgnoreCase(String rmaNumber);

    List<ReturnRequest> findAllByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<ReturnRequest> findAllByOrderIdOrderByCreatedAtDesc(Integer orderId);

    List<ReturnRequest> findAllByOrderIdAndOrderLineId(Integer orderId, Integer orderLineId);

    List<ReturnRequest> findAllByOrderByCreatedAtDesc();

    List<ReturnRequest> findAllByStatusOrderByCreatedAtDesc(ReturnStatus status);
}
