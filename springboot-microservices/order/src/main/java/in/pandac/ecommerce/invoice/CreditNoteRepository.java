package in.pandac.ecommerce.invoice;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CreditNoteRepository extends JpaRepository<CreditNote, Long> {

    Optional<CreditNote> findByRefundReferenceId(String refundReferenceId);

    List<CreditNote> findAllByInvoiceIdOrderByIssuedDateDesc(Long invoiceId);

    List<CreditNote> findAllByInvoiceIdInOrderByIssuedDateDesc(Collection<Long> invoiceIds);

    List<CreditNote> findAllByOrderIdOrderByIssuedDateDesc(Integer orderId);
}
