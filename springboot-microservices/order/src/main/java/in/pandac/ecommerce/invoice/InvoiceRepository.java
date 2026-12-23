package in.pandac.ecommerce.invoice;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByOrderId(Integer orderId);

    Optional<Invoice> findByInvoiceNumberIgnoreCase(String invoiceNumber);

    List<Invoice> findAllByCustomerIdOrderByInvoiceDateDesc(String customerId);

    List<Invoice> findAllByOrderByInvoiceDateDesc();
}
