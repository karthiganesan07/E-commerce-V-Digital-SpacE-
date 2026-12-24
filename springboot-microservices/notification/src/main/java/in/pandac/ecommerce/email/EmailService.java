package in.pandac.ecommerce.email;

import in.pandac.ecommerce.email.EmailAddressValidator.DeliveryValidationResult;
import in.pandac.ecommerce.kafka.order.Product;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
@Slf4j
@RequiredArgsConstructor
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final SpringTemplateEngine templateEngine;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:}")
    private String fromAddress;

    @Value("${app.mail.allow-local-test-domains:true}")
    private boolean allowLocalTestDomains;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${spring.mail.properties.mail.smtp.auth:false}")
    private boolean smtpAuthEnabled;

    @Value("${app.mail.max-attachment-bytes:5242880}")
    private long maxAttachmentBytes = 5L * 1024L * 1024L;

    private static final Pattern SAFE_PDF_FILENAME = Pattern.compile("^[A-Za-z0-9._-]+\\.pdf$");

    public record EmailAttachment(String filename, String contentType, byte[] content) {}

    @Async
    public void sendPaymentSuccessEmail(
            String destinationEmail,
            String customerName,
            BigDecimal amount,
            String orderReference
    ) {
        sendPaymentSuccessEmailWithAttachment(destinationEmail, customerName, amount, orderReference, null);
    }

    @Async
    public void sendPaymentSuccessEmailWithAttachment(
            String destinationEmail,
            String customerName,
            BigDecimal amount,
            String orderReference,
            EmailAttachment attachment
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", customerName);
        variables.put("amount", amount);
        variables.put("orderReference", orderReference);

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.PAYMENT_CONFIRMATION.getSubject(),
                EmailTemplates.PAYMENT_CONFIRMATION.getTemplate(),
                variables,
                attachment != null ? List.of(attachment) : List.of()
        );
    }

    @Async
    public void sendPaymentFailureEmail(
            String destinationEmail,
            String customerName,
            BigDecimal amount,
            String orderReference,
            String reason
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", customerName);
        variables.put("amount", amount);
        variables.put("orderReference", orderReference);
        variables.put("reason", reason != null ? reason : "Payment declined");

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.PAYMENT_FAILED.getSubject(),
                EmailTemplates.PAYMENT_FAILED.getTemplate(),
                variables
        );
    }

    @Async
    public void sendRefundSuccessEmail(
            String destinationEmail,
            String customerName,
            Integer orderId,
            String orderReference,
            BigDecimal refundAmount,
            String refundStatus,
            String refundReferenceId,
            String refundDate,
            String reason
    ) {
        Map<String, Object> variables = buildRefundVariables(
                customerName, orderId, orderReference, refundAmount,
                refundStatus != null ? refundStatus : "REFUNDED",
                refundReferenceId, refundDate, reason
        );
        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.REFUND_PROCESSED.getSubject() + " (" + orderReference + ")",
                EmailTemplates.REFUND_PROCESSED.getTemplate(),
                variables
        );
    }

    @Async
    public void sendRefundFailureEmail(
            String destinationEmail,
            String customerName,
            Integer orderId,
            String orderReference,
            BigDecimal refundAmount,
            String refundStatus,
            String refundReferenceId,
            String refundDate,
            String reason
    ) {
        Map<String, Object> variables = buildRefundVariables(
                customerName, orderId, orderReference, refundAmount,
                refundStatus != null ? refundStatus : "REFUND_FAILED",
                refundReferenceId, refundDate,
                reason != null && !reason.isBlank() ? reason : "Refund could not be processed by the payment gateway."
        );
        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.REFUND_FAILED.getSubject() + " (" + orderReference + ")",
                EmailTemplates.REFUND_FAILED.getTemplate(),
                variables
        );
    }

    public String renderTemplate(String templateName, Map<String, Object> variables) {
        Context context = new Context();
        context.setVariables(variables);
        return templateEngine.process(templateName, context);
    }

    private Map<String, Object> buildRefundVariables(
            String customerName,
            Integer orderId,
            String orderReference,
            BigDecimal refundAmount,
            String refundStatus,
            String refundReferenceId,
            String refundDate,
            String reason
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", customerName != null && !customerName.isBlank() ? customerName : "Customer");
        variables.put("orderId", orderId);
        variables.put("orderReference", orderReference != null ? orderReference : "N/A");
        variables.put("refundAmount", refundAmount != null ? refundAmount : BigDecimal.ZERO);
        variables.put("refundStatus", refundStatus);
        variables.put("refundReferenceId", refundReferenceId != null && !refundReferenceId.isBlank() ? refundReferenceId : "N/A");
        variables.put("refundDate", refundDate != null && !refundDate.isBlank() ? refundDate : "N/A");
        variables.put("reason", reason);
        return variables;
    }

    @Async
    public void sendOrderSuccessEmail(
            String destinationEmail,
            String customerName,
            BigDecimal amount,
            String orderReference,
            List<Product> products
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", customerName);
        variables.put("totalAmount", amount);
        variables.put("orderReference", orderReference);
        variables.put("products", products);

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.ORDER_CONFIRMATION.getSubject(),
                EmailTemplates.ORDER_CONFIRMATION.getTemplate(),
                variables
        );
    }

    @Async
    public void sendOrderStatusEmail(
            String destinationEmail,
            String customerName,
            String orderReference,
            String previousStatus,
            String newStatus,
            String reason
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", customerName);
        variables.put("orderReference", orderReference);
        variables.put("previousStatus", previousStatus);
        variables.put("newStatus", newStatus);
        variables.put("reason", reason);

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.ORDER_STATUS_UPDATED.getSubject() + " (" + orderReference + ")",
                EmailTemplates.ORDER_STATUS_UPDATED.getTemplate(),
                variables
        );
    }

    @Async
    public void sendRefundSuccessEmailWithAttachment(
            String destinationEmail,
            String customerName,
            Integer orderId,
            String orderReference,
            BigDecimal refundAmount,
            String refundStatus,
            String refundReferenceId,
            String refundDate,
            String reason,
            EmailAttachment attachment
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", (customerName == null || customerName.isBlank()) ? "Customer" : customerName);
        variables.put("orderId", orderId != null ? orderId : "N/A");
        variables.put("orderReference", (orderReference == null || orderReference.isBlank()) ? "Order" : orderReference);
        variables.put("refundAmount", refundAmount != null ? refundAmount : BigDecimal.ZERO);
        variables.put("refundStatus", (refundStatus == null || refundStatus.isBlank()) ? "REFUNDED" : refundStatus);
        variables.put("refundReferenceId", (refundReferenceId == null || refundReferenceId.isBlank()) ? "N/A" : refundReferenceId);
        variables.put("refundDate", (refundDate == null || refundDate.isBlank()) ? "" : refundDate);
        variables.put("reason", (reason == null || reason.isBlank()) ? "Order refund" : reason);

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.REFUND_PROCESSED.getSubject() + " (" + variables.get("orderReference") + ")",
                EmailTemplates.REFUND_PROCESSED.getTemplate(),
                variables,
                attachment != null ? List.of(attachment) : List.of()
        );
    }

    @Async
    public void sendPasswordResetEmail(
            String destinationEmail,
            String customerName,
            String actionUrl,
            int expiresMinutes
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", (customerName == null || customerName.isBlank()) ? "Customer" : customerName);
        variables.put("actionUrl", actionUrl != null ? actionUrl : "");
        variables.put("expiresMinutes", expiresMinutes > 0 ? expiresMinutes : 30);

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.PASSWORD_RESET.getSubject(),
                EmailTemplates.PASSWORD_RESET.getTemplate(),
                variables,
                List.of()
        );
    }

    @Async
    public void sendEmailVerificationEmail(
            String destinationEmail,
            String customerName,
            String actionUrl,
            int expiresMinutes
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", (customerName == null || customerName.isBlank()) ? "Customer" : customerName);
        variables.put("actionUrl", actionUrl != null ? actionUrl : "");
        variables.put("expiresMinutes", expiresMinutes > 0 ? expiresMinutes : 1440);

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.EMAIL_VERIFICATION.getSubject(),
                EmailTemplates.EMAIL_VERIFICATION.getTemplate(),
                variables,
                List.of()
        );
    }

    @Async
    public void sendRestockAlertEmail(
            String destinationEmail,
            String productName,
            String productSku,
            BigDecimal unitPrice,
            double newQuantity,
            String productUrl
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("productName", productName != null ? productName : "Product");
        variables.put("productSku", productSku != null ? productSku : "N/A");
        variables.put("unitPrice", unitPrice != null ? unitPrice : BigDecimal.ZERO);
        variables.put("newQuantity", (long) Math.max(0, Math.floor(newQuantity)));
        variables.put("productUrl", productUrl != null ? productUrl : "");

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.RESTOCK_ALERT.getSubject() + ": " + variables.get("productName"),
                EmailTemplates.RESTOCK_ALERT.getTemplate(),
                variables,
                List.of()
        );
    }

    private void sendHtmlEmail(
            String destinationEmail,
            String subject,
            String templateName,
            Map<String, Object> variables
    ) {
        sendHtmlEmail(destinationEmail, subject, templateName, variables, List.of());
    }

    private void sendHtmlEmail(
            String destinationEmail,
            String subject,
            String templateName,
            Map<String, Object> variables,
            List<EmailAttachment> attachments
    ) {
        if (!mailEnabled) {
            log.info("Email delivery disabled (MAIL_ENABLED=false); skipping template={} orderRef={} status={}",
                    templateName, variables.get("orderReference"), variables.get("refundStatus"));
            return;
        }

        DeliveryValidationResult validation = EmailAddressValidator.validateForDelivery(
                destinationEmail,
                mailHost,
                fromAddress,
                smtpAuthEnabled,
                mailUsername,
                mailPassword,
                allowLocalTestDomains
        );
        if (!validation.allowed()) {
            log.warn("Skipped email delivery template={} orderRef={} recipient={} reason={}",
                    templateName,
                    variables.get("orderReference"),
                    EmailAddressValidator.maskForLog(destinationEmail),
                    validation.rejectReason());
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("JavaMailSender bean unavailable (check MAIL_HOST/spring.mail configuration); skipping template={} orderRef={}",
                    templateName, variables.get("orderReference"));
            return;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, UTF_8.name());
            helper.setFrom(validation.effectiveFrom());
            helper.setTo(validation.normalizedRecipient());
            helper.setSubject(subject);

            String html = renderTemplate(templateName, variables);
            helper.setText(html, true);

            attachValidatedPdfs(helper, attachments, templateName);

            mailSender.send(mimeMessage);
            log.info("Email dispatched via {} template={} orderRef={}",
                    validation.localSink() ? "local SMTP sink" : "external SMTP",
                    templateName,
                    variables.get("orderReference"));
        } catch (MessagingException ex) {
            log.warn("Failed to build email template={} orderRef={} err={}",
                    templateName, variables.get("orderReference"), ex.getMessage());
        } catch (MailException ex) {
            log.warn("SMTP delivery failed template={} orderRef={} recipient={} err={}",
                    templateName,
                    variables.get("orderReference"),
                    EmailAddressValidator.maskForLog(validation.normalizedRecipient()),
                    ex.getClass().getSimpleName());
        } catch (Exception ex) {
            log.warn("Unexpected email dispatch error template={} orderRef={} err={}",
                    templateName, variables.get("orderReference"), ex.getClass().getSimpleName());
        }
    }

    private void attachValidatedPdfs(
            MimeMessageHelper helper,
            List<EmailAttachment> attachments,
            String templateName
    ) throws MessagingException {
        if (attachments == null || attachments.isEmpty()) {
            return;
        }
        long limit = maxAttachmentBytes > 0 ? maxAttachmentBytes : 5L * 1024L * 1024L;
        for (EmailAttachment att : attachments) {
            if (att == null || att.content() == null || att.content().length < 5) {
                continue;
            }
            if (att.content().length > limit) {
                log.warn("Skipped oversized PDF attachment template={} bytes={}", templateName, att.content().length);
                continue;
            }
            if (!"application/pdf".equalsIgnoreCase(att.contentType())) {
                log.warn("Skipped non-PDF email attachment template={} contentType={}", templateName, att.contentType());
                continue;
            }
            String header = new String(att.content(), 0, 5, StandardCharsets.US_ASCII);
            if (!"%PDF-".equals(header)) {
                log.warn("Skipped malformed PDF attachment without %PDF- signature template={}", templateName);
                continue;
            }
            String safeName = sanitizeAttachmentFilename(att.filename());
            helper.addAttachment(safeName, new ByteArrayResource(att.content()), "application/pdf");
        }
    }

    static String sanitizeAttachmentFilename(String raw) {
        if (raw == null || raw.isBlank()) {
            return "document.pdf";
        }
        String base = raw.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_").replace("..", "_");
        if (!cleaned.toLowerCase().endsWith(".pdf")) {
            cleaned = cleaned + ".pdf";
        }
        return SAFE_PDF_FILENAME.matcher(cleaned).matches() ? cleaned : "document.pdf";
    }
}
