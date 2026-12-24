package in.pandac.ecommerce;

import in.pandac.ecommerce.email.BillingAttachmentClient;
import in.pandac.ecommerce.email.EmailService;
import in.pandac.ecommerce.email.EmailService.EmailAttachment;
import in.pandac.ecommerce.email.EmailTemplates;
import in.pandac.ecommerce.kafka.NotificationsConsumer;
import in.pandac.ecommerce.kafka.PhaseBNotificationsConsumer;
import in.pandac.ecommerce.kafka.auth.AuthEmailEvent;
import in.pandac.ecommerce.kafka.payment.PaymentConfirmation;
import in.pandac.ecommerce.kafka.payment.PaymentMethod;
import in.pandac.ecommerce.kafka.restock.RestockNotificationEvent;
import in.pandac.ecommerce.notification.CustomerLookupClient;
import in.pandac.ecommerce.notification.CustomerLookupClient.CustomerProfile;
import in.pandac.ecommerce.notification.Notification;
import in.pandac.ecommerce.notification.NotificationRepository;
import in.pandac.ecommerce.notification.NotificationType;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationPhaseBTest {

    @Mock private NotificationRepository repository;
    @Mock private EmailService emailService;
    @Mock private CustomerLookupClient customerLookupClient;
    @Mock private BillingAttachmentClient billingAttachmentClient;
    @Mock private ObjectProvider<JavaMailSender> mailSenderProvider;
    @Mock private JavaMailSender mailSender;

    private SpringTemplateEngine templateEngine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML");
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    @Test
    void phaseBTemplates_renderVdigitalSpaceBranding() {
        EmailService real = new EmailService(mailSenderProvider, templateEngine());

        String resetHtml = real.renderTemplate(EmailTemplates.PASSWORD_RESET.getTemplate(), Map.of(
                "customerName", "Riya",
                "actionUrl", "http://localhost:5174/reset-password?token=abc",
                "expiresMinutes", 30
        ));
        assertThat(resetHtml).contains("V DigitaL SpacE").contains("Reset Password").contains("30");

        String verifyHtml = real.renderTemplate(EmailTemplates.EMAIL_VERIFICATION.getTemplate(), Map.of(
                "customerName", "Riya",
                "actionUrl", "http://localhost:5174/verify-email?token=xyz",
                "expiresMinutes", 1440
        ));
        assertThat(verifyHtml).contains("V DigitaL SpacE").contains("Verify Email Address");

        String restockHtml = real.renderTemplate(EmailTemplates.RESTOCK_ALERT.getTemplate(), Map.of(
                "productName", "RTX 4070",
                "productSku", "GPU-4070",
                "unitPrice", new BigDecimal("55000.00"),
                "newQuantity", 5,
                "productUrl", "http://localhost:5174/products/44"
        ));
        assertThat(restockHtml).contains("V DigitaL SpacE").contains("RTX 4070").contains("GPU-4070").contains("INR 55000.00");
    }

    @Test
    void consumeAuthEmailAndRestockEvents_handleDedupAndDispatch() {
        PhaseBNotificationsConsumer consumer = new PhaseBNotificationsConsumer(
                repository, emailService, "http://localhost:5174"
        );

        consumer.consumeAuthEmailEvent(new AuthEmailEvent(
                "ev-1", "PASSWORD_RESET", "cust-1", "riya@example.com", "Riya",
                "http://localhost:5174/reset-password?token=tok1", 30, Instant.now()
        ), "corr-1");
        verify(emailService).sendPasswordResetEmail(
                "riya@example.com", "Riya", "http://localhost:5174/reset-password?token=tok1", 30
        );

        consumer.consumeAuthEmailEvent(new AuthEmailEvent(
                "ev-2", "EMAIL_VERIFICATION", "cust-1", "riya@example.com", "Riya",
                "http://localhost:5174/verify-email?token=tok2", 1440, Instant.now()
        ), "corr-2");
        verify(emailService).sendEmailVerificationEmail(
                "riya@example.com", "Riya", "http://localhost:5174/verify-email?token=tok2", 1440
        );

        var restock = new RestockNotificationEvent(
                12L, "cust-1", "riya@example.com", 44, "GPU-4070", "RTX 4070",
                null, 5.0, new BigDecimal("55000.00"), true, LocalDateTime.of(2026, 12, 24, 9, 0)
        );
        when(repository.existsByDedupeKey(any())).thenReturn(false).thenReturn(true);
        consumer.consumeRestockEvent(restock, "corr-r1");
        consumer.consumeRestockEvent(restock, "corr-r2");

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getType()).isEqualTo(NotificationType.RESTOCK_ALERT);
        assertThat(saved.getValue().getRecipientCustomerId()).isEqualTo("cust-1");
        verify(emailService, times(1)).sendRestockAlertEmail(
                "riya@example.com", "RTX 4070", "GPU-4070", new BigDecimal("55000.00"), 5.0,
                "http://localhost:5174/products/44"
        );

        assertThatThrownBy(() -> consumer.consumeRestockEvent(
                new RestockNotificationEvent(1L, "", "", null, null, null, null, 0, null, false, null),
                "corr-bad"
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void emailAttachmentValidation_attachesValidPdf_andFiltersBadOrOversizedAttachments() throws Exception {
        EmailService real = new EmailService(mailSenderProvider, templateEngine());
        ReflectionTestUtils.setField(real, "mailEnabled", true);
        ReflectionTestUtils.setField(real, "mailHost", "localhost");
        ReflectionTestUtils.setField(real, "fromAddress", "no-reply@localhost");
        ReflectionTestUtils.setField(real, "maxAttachmentBytes", 1024L);

        MimeMessage mime = new MimeMessage((Session) null);
        ReflectionTestUtils.setField(real, "allowLocalTestDomains", true);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        byte[] validPdf = "%PDF-1.4\n1 0 obj<<>>endobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        EmailAttachment valid = new EmailAttachment("invoice-VDS-1.pdf", "application/pdf", validPdf);
        real.sendPaymentSuccessEmailWithAttachment("asha.rao@gmail.com", "Asha", new BigDecimal("500.00"), "ORD-1", valid);

        verify(mailSender).send(mime);
        assertThat(mime.getContent()).isInstanceOf(Multipart.class);

        // Oversized and non-PDF attachments are safely ignored without crashing
        MimeMessage mime2 = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mime2);
        byte[] badBytes = "NOT-A-PDF".getBytes(StandardCharsets.US_ASCII);
        real.sendRefundSuccessEmailWithAttachment(
                "asha.rao@gmail.com", "Asha", 10, "ORD-10", new BigDecimal("100.00"),
                "REFUNDED", "rfnd_1", "24 Dec 2026", "Return",
                new EmailAttachment("../../evil.exe", "text/plain", badBytes)
        );
        verify(mailSender, times(2)).send(any(MimeMessage.class));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentDispositionFormData("attachment", "../invoice-VDS-99.pdf");
        assertThat(BillingAttachmentClient.extractSafeFilename(headers, "fallback.pdf"))
                .doesNotContain("..")
                .doesNotContain("/")
                .endsWith(".pdf");
    }

    @Test
    void consumerAttachesInvoiceAndCreditNotePdfs_whenAvailable_andFallsBackWhenMissing() {
        NotificationsConsumer consumer = new NotificationsConsumer(
                repository, emailService, customerLookupClient, billingAttachmentClient
        );
        byte[] pdfBytes = "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII);
        EmailAttachment inv = new EmailAttachment("invoice-VDS-100.pdf", "application/pdf", pdfBytes);
        EmailAttachment cn = new EmailAttachment("credit-note-VDS-CN-100.pdf", "application/pdf", pdfBytes);

        when(customerLookupClient.findCustomerById("c-1"))
                .thenReturn(Optional.of(new CustomerProfile("c-1", "Asha", "Rao", "asha@example.com")));
        when(billingAttachmentClient.fetchInvoicePdf(100)).thenReturn(Optional.of(inv));
        when(billingAttachmentClient.fetchCreditNotePdf(100)).thenReturn(Optional.of(cn));

        consumer.consumePaymentNotification(new PaymentConfirmation(
                "ORD-100", new BigDecimal("499.00"), PaymentMethod.RAZORPAY,
                "Asha", "Rao", "", 100, "c-1", "SUCCEEDED", null, "pay_100"
        ), "corr-p1");

        verify(emailService).sendPaymentSuccessEmailWithAttachment(
                eq("asha@example.com"), eq("Asha Rao"), eq(new BigDecimal("499.00")), eq("ORD-100"), eq(inv)
        );

        consumer.consumePaymentNotification(new PaymentConfirmation(
                "ORD-100", new BigDecimal("499.00"), PaymentMethod.RAZORPAY,
                "Asha", "Rao", "", 100, "c-1", "REFUNDED", "Approved return", "rfnd_100",
                "rfnd_100", "2026-12-24T10:00:00"
        ), "corr-r1");

        verify(emailService).sendRefundSuccessEmailWithAttachment(
                eq("asha@example.com"), eq("Asha Rao"), eq(100), eq("ORD-100"),
                eq(new BigDecimal("499.00")), eq("REFUNDED"), eq("rfnd_100"), any(), eq("Approved return"), eq(cn)
        );

        // Fallback when PDF fetch returns empty
        when(billingAttachmentClient.fetchInvoicePdf(101)).thenReturn(Optional.empty());
        consumer.consumePaymentNotification(new PaymentConfirmation(
                "ORD-101", new BigDecimal("199.00"), PaymentMethod.RAZORPAY,
                "Asha", "Rao", "", 101, "c-1", "SUCCEEDED", null, "pay_101"
        ), "corr-p2");
        verify(emailService).sendPaymentSuccessEmail(
                eq("asha@example.com"), eq("Asha Rao"), eq(new BigDecimal("199.00")), eq("ORD-101")
        );
    }
}
