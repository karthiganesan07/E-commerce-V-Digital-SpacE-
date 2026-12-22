package in.pandac.ecommerce.email;

import in.pandac.ecommerce.kafka.order.Product;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
@Slf4j
@RequiredArgsConstructor
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final SpringTemplateEngine templateEngine;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:noreply@deskforge.local}")
    private String fromAddress;

    @Async
    public void sendPaymentSuccessEmail(
            String destinationEmail,
            String customerName,
            BigDecimal amount,
            String orderReference
    ) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("customerName", customerName);
        variables.put("amount", amount);
        variables.put("orderReference", orderReference);

        sendHtmlEmail(
                destinationEmail,
                EmailTemplates.PAYMENT_CONFIRMATION.getSubject(),
                EmailTemplates.PAYMENT_CONFIRMATION.getTemplate(),
                variables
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

    private void sendHtmlEmail(
            String destinationEmail,
            String subject,
            String templateName,
            Map<String, Object> variables
    ) {
        if (!mailEnabled) {
            log.info("Email delivery disabled (MAIL_ENABLED=false); skipping template={} orderRef={}",
                    templateName, variables.get("orderReference"));
            return;
        }
        if (destinationEmail == null || destinationEmail.isBlank()) {
            return;
        }
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("JavaMailSender bean unavailable; skipping template={}", templateName);
            return;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, UTF_8.name());
            helper.setFrom(fromAddress);
            helper.setTo(destinationEmail);
            helper.setSubject(subject);

            Context context = new Context();
            context.setVariables(variables);
            String html = templateEngine.process(templateName, context);
            helper.setText(html, true);

            mailSender.send(mimeMessage);
            log.info("Email sent via MailDev/SMTP template={} to={}", templateName, destinationEmail);
        } catch (MessagingException ex) {
            log.warn("Failed to send email template={} to={} err={}", templateName, destinationEmail, ex.getMessage());
        }
    }
}
