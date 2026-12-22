package in.pandac.ecommerce.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Integer> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    Optional<Payment> findByTransactionId(String transactionId);

    Optional<Payment> findByRazorpayOrderId(String razorpayOrderId);

    Optional<Payment> findByRazorpayPaymentId(String razorpayPaymentId);

    Optional<Payment> findByRefundId(String refundId);

    Optional<Payment> findTopByOrderIdAndStatusOrderByIdDesc(Integer orderId, PaymentStatus status);

    boolean existsByOrderIdAndStatus(Integer orderId, PaymentStatus status);

    boolean existsByOrderIdAndStatusIn(Integer orderId, Collection<PaymentStatus> statuses);

    boolean existsByOrderIdAndIdNotAndStatusIn(Integer orderId, Integer excludedId, Collection<PaymentStatus> statuses);

    List<Payment> findAllByCustomerIdOrderByCreatedDateDesc(String customerId);

    List<Payment> findAllByOrderIdOrderByCreatedDateDesc(Integer orderId);

    List<Payment> findAllByOrderByCreatedDateDesc();
}
