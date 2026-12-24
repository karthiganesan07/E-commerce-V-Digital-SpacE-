package in.pandac.ecommerce.invoice;

import in.pandac.ecommerce.invoice.InvoiceService.PdfDownload;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal-only endpoints consumed by Notification Service (EXT-12) over the
 * shared X-Internal-Service-Token channel to fetch Invoice and Credit Note PDFs
 * for transactional email attachments. Blocked at API Gateway (403).
 */
@RestController
@RequestMapping("/api/v1/internal/billing")
@RequiredArgsConstructor
public class InternalBillingController {

    private final InvoiceService invoiceService;

    @GetMapping(value = "/invoice-by-order/{orderId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadInvoicePdfByOrder(@PathVariable Integer orderId) {
        PdfDownload pdf = invoiceService.getOrCreateInvoicePdfForOrderInternal(orderId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pdf.filename() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf.content());
    }

    @GetMapping(value = "/credit-note-by-order/{orderId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadCreditNotePdfByOrder(@PathVariable Integer orderId) {
        return invoiceService.findOrCreateCreditNotePdfForOrderInternal(orderId)
                .map(pdf -> ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pdf.filename() + "\"")
                        .contentType(MediaType.APPLICATION_PDF)
                        .body(pdf.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
