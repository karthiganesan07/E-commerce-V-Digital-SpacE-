package in.pandac.ecommerce.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * Fetches Invoice and Credit Note PDFs from Order Service's internal billing endpoint
 * for authenticated transactional email attachments (EXT-12).
 * Fails closed/gracefully so email delivery never leaks bytes or aborts checkout/refunds.
 */
@Component
@Slf4j
public class BillingAttachmentClient {

    public static final String INTERNAL_HEADER = "X-Internal-Service-Token";
    private static final long DEFAULT_MAX_BYTES = 5L * 1024L * 1024L;

    private final RestClient restClient;
    private final String orderServiceBaseUrl;
    private final String internalToken;
    private final long maxAttachmentBytes;

    public BillingAttachmentClient(String orderServiceBaseUrl, String internalToken) {
        this(orderServiceBaseUrl, internalToken, DEFAULT_MAX_BYTES);
    }

    @Autowired
    public BillingAttachmentClient(
            @Value("${application.config.order-base-url:http://localhost:8070}") String orderServiceBaseUrl,
            @Value("${app.security.internal-token:}") String internalToken,
            @Value("${app.mail.max-attachment-bytes:5242880}") long maxAttachmentBytes
    ) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(3));
        rf.setReadTimeout(Duration.ofSeconds(6));
        this.restClient = RestClient.builder().requestFactory(rf).build();
        this.orderServiceBaseUrl = orderServiceBaseUrl != null
                ? orderServiceBaseUrl.replaceAll("/+$", "")
                : "http://localhost:8070";
        this.internalToken = internalToken != null ? internalToken.trim() : "";
        this.maxAttachmentBytes = maxAttachmentBytes > 0 ? maxAttachmentBytes : DEFAULT_MAX_BYTES;
    }

    public Optional<EmailService.EmailAttachment> fetchInvoicePdf(Integer orderId) {
        if (orderId == null) {
            return Optional.empty();
        }
        return fetchPdf(
                orderServiceBaseUrl + "/api/v1/internal/billing/invoice-by-order/" + orderId + "/pdf",
                "invoice-order-" + orderId + ".pdf",
                "invoice",
                orderId
        );
    }

    public Optional<EmailService.EmailAttachment> fetchCreditNotePdf(Integer orderId) {
        if (orderId == null) {
            return Optional.empty();
        }
        return fetchPdf(
                orderServiceBaseUrl + "/api/v1/internal/billing/credit-note-by-order/" + orderId + "/pdf",
                "credit-note-order-" + orderId + ".pdf",
                "credit-note",
                orderId
        );
    }

    private Optional<EmailService.EmailAttachment> fetchPdf(
            String url,
            String fallbackFilename,
            String kind,
            Integer orderId
    ) {
        try {
            ResponseEntity<byte[]> response = restClient.get()
                    .uri(url)
                    .headers(h -> {
                        if (!internalToken.isEmpty()) {
                            h.set(INTERNAL_HEADER, internalToken);
                        }
                    })
                    .retrieve()
                    .toEntity(byte[].class);

            byte[] body = response.getBody();
            if (!isValidPdfPayload(body)) {
                log.warn("Skipped {} PDF attachment for orderId={}: invalid or oversized payload", kind, orderId);
                return Optional.empty();
            }
            String filename = extractSafeFilename(response.getHeaders(), fallbackFilename);
            return Optional.of(new EmailService.EmailAttachment(filename, "application/pdf", body));
        } catch (Exception ex) {
            log.debug("Unavailable {} PDF attachment for orderId={}: {}", kind, orderId, ex.getMessage());
            return Optional.empty();
        }
    }

    boolean isValidPdfPayload(byte[] bytes) {
        if (bytes == null || bytes.length < 5 || bytes.length > maxAttachmentBytes) {
            return false;
        }
        String prefix = new String(bytes, 0, 5, StandardCharsets.US_ASCII);
        return "%PDF-".equals(prefix);
    }

    public static String extractSafeFilename(HttpHeaders headers, String fallback) {
        if (headers != null) {
            ContentDisposition cd = headers.getContentDisposition();
            String raw = cd != null ? cd.getFilename() : null;
            if (raw != null && !raw.isBlank()) {
                String cleaned = raw.replaceAll("[^A-Za-z0-9._-]", "_");
                if (cleaned.toLowerCase().endsWith(".pdf") && !cleaned.contains("..")) {
                    return cleaned;
                }
            }
        }
        return fallback;
    }
}
