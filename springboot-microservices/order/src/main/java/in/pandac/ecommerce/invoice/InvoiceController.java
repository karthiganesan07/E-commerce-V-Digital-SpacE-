package in.pandac.ecommerce.invoice;

import in.pandac.ecommerce.invoice.InvoiceDtos.CreditNoteResponse;
import in.pandac.ecommerce.invoice.InvoiceDtos.InvoiceResponse;
import in.pandac.ecommerce.invoice.InvoiceService.PdfDownload;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class InvoiceController {

    private final InvoiceService invoiceService;

    @GetMapping("/api/v1/invoices/me")
    public ResponseEntity<List<InvoiceResponse>> getMyInvoices(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId
    ) {
        return ResponseEntity.ok(invoiceService.getMyInvoices(requesterId));
    }

    @GetMapping("/api/v1/invoices/order/{orderId}")
    public ResponseEntity<InvoiceResponse> getByOrderId(
            @PathVariable Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(invoiceService.getInvoiceByOrderId(orderId, requesterId, requesterRole));
    }

    @PostMapping("/api/v1/invoices/order/{orderId}")
    public ResponseEntity<InvoiceResponse> generateOrGetForOrder(
            @PathVariable Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(invoiceService.getOrCreateInvoice(orderId, requesterId, requesterRole));
    }

    @GetMapping("/api/v1/invoices/{invoiceId}")
    public ResponseEntity<InvoiceResponse> getById(
            @PathVariable Long invoiceId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(invoiceService.getInvoiceById(invoiceId, requesterId, requesterRole));
    }

    @GetMapping("/api/v1/invoices/{invoiceId}/pdf")
    public ResponseEntity<byte[]> downloadInvoicePdf(
            @PathVariable Long invoiceId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        PdfDownload download = invoiceService.getInvoicePdf(invoiceId, requesterId, requesterRole);
        return buildPdfResponse(download);
    }

    @PostMapping("/api/v1/invoices/order/{orderId}/credit-note")
    public ResponseEntity<CreditNoteResponse> generateOrGetCreditNote(
            @PathVariable Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) CreditNoteRequest body
    ) {
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(invoiceService.getOrCreateCreditNote(orderId, reason, requesterId, requesterRole));
    }

    @GetMapping("/api/v1/invoices/credit-notes/{creditNoteId}/pdf")
    public ResponseEntity<byte[]> downloadCreditNotePdf(
            @PathVariable Long creditNoteId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        PdfDownload download = invoiceService.getCreditNotePdf(creditNoteId, requesterId, requesterRole);
        return buildPdfResponse(download);
    }

    @GetMapping("/api/v1/admin/invoices")
    public ResponseEntity<List<InvoiceResponse>> searchAdminInvoices(
            @RequestParam(required = false) Integer orderId,
            @RequestParam(required = false) String invoiceNumber,
            @RequestParam(required = false) String customerId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(invoiceService.searchAdminInvoices(orderId, invoiceNumber, customerId, requesterRole));
    }

    private ResponseEntity<byte[]> buildPdfResponse(PdfDownload download) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(
                ContentDisposition.attachment()
                        .filename(download.filename(), StandardCharsets.UTF_8)
                        .build()
        );
        headers.setCacheControl("no-store");
        headers.add("X-Content-Type-Options", "nosniff");
        return ResponseEntity.ok().headers(headers).body(download.content());
    }

    public record CreditNoteRequest(String reason) {}
}
