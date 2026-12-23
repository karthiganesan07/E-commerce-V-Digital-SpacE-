package in.pandac.ecommerce;

import in.pandac.ecommerce.email.EmailService;
import in.pandac.ecommerce.email.EmailTemplates;
import in.pandac.ecommerce.kafka.NotificationsConsumer;
import in.pandac.ecommerce.kafka.payment.PaymentConfirmation;
import in.pandac.ecommerce.kafka.payment.PaymentMethod;
import in.pandac.ecommerce.notification.CustomerLookupClient;
import in.pandac.ecommerce.notification.CustomerLookupClient.CustomerProfile;
import in.pandac.ecommerce.notification.Notification;
import in.pandac.ecommerce.notification.NotificationRepository;
import in.pandac.ecommerce.notification.NotificationType;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundEmailAndWebhookTest {

    @Mock private NotificationRepository repository;
    @Mock private EmailService emailService;
    @Mock private CustomerLookupClient customerLookupClient;
    @Mock private ObjectProvider<JavaMailSender> mailSenderProvider;
    @Mock private JavaMailSender mailSender;

    private SpringTemplateEngine createTemplateEngine() {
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
    void refundHtmlTemplates_renderBrandingAndAllRequiredDetails() {
        EmailService realEmailService = new EmailService(mailSenderProvider, createTemplateEngine());

        String successHtml = realEmailService.renderTemplate(
                EmailTemplates.REFUND_PROCESSED.getTemplate(),
                Map.of(
                        "customerName", "Asha Rao",
                        "orderId", 406,
                        "orderReference", "ORD-261222-406",
                        "refundAmount", new BigDecimal("99.99"),
                        "refundStatus", "REFUNDED",
                        "refundReferenceId", "rfnd_UEy6TJumFNGLCe",
                        "refundDate", "22 Dec 2026, 11:30",
                        "reason", "Cancelled by customer"
                )
        );
        assertThat(successHtml)
                .contains("V DigitaL SpacE")
                .contains("Asha Rao")
                .contains("#406")
                .contains("ORD-261222-406")
                .contains("INR 99.99")
                .contains("REFUNDED")
                .contains("rfnd_UEy6TJumFNGLCe")
                .contains("22 Dec 2026, 11:30")
                .contains("Cancelled by customer");

        String failHtml = realEmailService.renderTemplate(
                EmailTemplates.REFUND_FAILED.getTemplate(),
                Map.of(
                        "customerName", "Asha Rao",
                        "orderId", 407,
                        "orderReference", "ORD-261222-407",
                        "refundAmount", new BigDecimal("259.98"),
                        "refundStatus", "REFUND_FAILED",
                        "refundReferenceId", "rfnd_fail_407",
                        "refundDate", "22 Dec 2026, 12:00",
                        "reason", "Gateway temporarily rejected refund"
                )
        );
        assertThat(failHtml)
                .contains("V DigitaL SpacE")
                .contains("#407")
                .contains("INR 259.98")
                .contains("REFUND_FAILED")
                .contains("rfnd_fail_407")
                .contains("Gateway temporarily rejected refund");
    }

    @Test
    void mailDisabledScenario_skipsSmtpSafelyWithoutInvokingMailSender() {
        EmailService realEmailService = new EmailService(mailSenderProvider, createTemplateEngine());
        ReflectionTestUtils.setField(realEmailService, "mailEnabled", false);
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "noreply@vdigitalspace.local");

        realEmailService.sendRefundSuccessEmail(
                "asha@example.com", "Asha Rao", 406, "ORD-406",
                new BigDecimal("99.99"), "REFUNDED", "rfnd_406", "22 Dec 2026", "Cancelled"
        );

        verify(mailSenderProvider, never()).getIfAvailable();
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void smtpRuntimeFailure_isCaughtSafelyAndNeverBreaksTransaction() {
        EmailService realEmailService = new EmailService(mailSenderProvider, createTemplateEngine());
        ReflectionTestUtils.setField(realEmailService, "mailEnabled", true);
        ReflectionTestUtils.setField(realEmailService, "mailHost", "localhost");
        ReflectionTestUtils.setField(realEmailService, "allowLocalTestDomains", true);
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "no-reply@localhost");

        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(mime);
        doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(MimeMessage.class));

        assertThatCode(() -> realEmailService.sendRefundSuccessEmail(
                "asha@example.com", "Asha Rao", 406, "ORD-406",
                new BigDecimal("99.99"), "REFUNDED", "rfnd_406", "22 Dec 2026", "Cancelled"
        )).doesNotThrowAnyException();
        verify(mailSender).send(mime);
    }

    @Test
    void refundSuccess_resolvesCustomerEmail_andPreventsDuplicateNotificationsAndEmails() {
        NotificationsConsumer consumer = new NotificationsConsumer(repository, emailService, customerLookupClient);
        var event = new PaymentConfirmation(
                "ORD-406", new BigDecimal("99.99"), PaymentMethod.RAZORPAY,
                "V DigitaL SpacE", "Customer", "", 406, "cust-406",
                "REFUNDED", "Order cancelled", "rfnd_406",
                "rfnd_406", "2026-12-22T11:30:00"
        );

        when(customerLookupClient.findCustomerById("cust-406"))
                .thenReturn(Optional.of(new CustomerProfile("cust-406", "Asha", "Rao", "asha@example.com")));
        when(repository.existsByDedupeKey("REFUNDED:406:rfnd_406:CUSTOMER")).thenReturn(false).thenReturn(true);
        when(repository.existsByDedupeKey("REFUNDED:406:rfnd_406:ADMIN")).thenReturn(false).thenReturn(true);

        consumer.consumePaymentNotification(event, "corr-1");
        consumer.consumePaymentNotification(event, "corr-2");

        verify(repository, times(2)).save(any(Notification.class)); // 1 customer + 1 admin total
        verify(emailService, times(1)).sendRefundSuccessEmail(
                eq("asha@example.com"),
                eq("Asha Rao"),
                eq(406),
                eq("ORD-406"),
                eq(new BigDecimal("99.99")),
                eq("REFUNDED"),
                eq("rfnd_406"),
                eq("22 Dec 2026, 11:30"),
                eq("Order cancelled")
        );
    }

    @Test
    void refundFailed_handlesConcurrentDuplicateKeyAndPreventsDuplicateEmail() {
        NotificationsConsumer consumer = new NotificationsConsumer(repository, emailService, customerLookupClient);
        var event = new PaymentConfirmation(
                "ORD-407", new BigDecimal("259.98"), PaymentMethod.RAZORPAY,
                "V DigitaL SpacE", "Customer", "", 407, "cust-407",
                "REFUND_FAILED", "Gateway rejected refund", "rfnd_407",
                "rfnd_407", "2026-12-22T12:00:00"
        );

        when(customerLookupClient.findCustomerById("cust-407"))
                .thenReturn(Optional.of(new CustomerProfile("cust-407", "Asha", "Rao", "asha@example.com")));
        when(repository.existsByDedupeKey(any())).thenReturn(false);
        when(repository.save(any(Notification.class)))
                .thenAnswer(inv -> inv.getArgument(0)) // customer first
                .thenAnswer(inv -> inv.getArgument(0)) // admin first
                .thenThrow(new DuplicateKeyException("dup customer")) // concurrent replay customer
                .thenThrow(new DuplicateKeyException("dup admin"));   // concurrent replay admin

        consumer.consumePaymentNotification(event, "corr-f1");
        consumer.consumePaymentNotification(event, "corr-f2");

        verify(emailService, times(1)).sendRefundFailureEmail(
                eq("asha@example.com"),
                eq("Asha Rao"),
                eq(407),
                eq("ORD-407"),
                eq(new BigDecimal("259.98")),
                eq("REFUND_FAILED"),
                eq("rfnd_407"),
                eq("22 Dec 2026, 12:00"),
                eq("Gateway rejected refund")
        );
    }

    @Test
    void notificationTypeIncludesPaymentRefunded() {
        assertThat(NotificationType.PAYMENT_REFUNDED.name()).isEqualTo("PAYMENT_REFUNDED");
    }
}
