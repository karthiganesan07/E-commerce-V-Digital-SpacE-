package in.pandac.ecommerce;

import in.pandac.ecommerce.email.EmailAddressValidator;
import in.pandac.ecommerce.email.EmailService;
import in.pandac.ecommerce.kafka.NotificationsConsumer;
import in.pandac.ecommerce.kafka.order.Customer;
import in.pandac.ecommerce.kafka.order.OrderConfirmation;
import in.pandac.ecommerce.kafka.order.OrderStatusEvent;
import in.pandac.ecommerce.kafka.payment.PaymentConfirmation;
import in.pandac.ecommerce.kafka.payment.PaymentMethod;
import in.pandac.ecommerce.notification.CustomerLookupClient;
import in.pandac.ecommerce.notification.CustomerLookupClient.CustomerProfile;
import in.pandac.ecommerce.notification.NotificationRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailValidationAndDeliveryTest {

    @Mock private ObjectProvider<JavaMailSender> mailSenderProvider;
    @Mock private JavaMailSender mailSender;
    @Mock private NotificationRepository repository;
    @Mock private CustomerLookupClient customerLookupClient;
    @Mock private EmailService mockEmailService;

    private EmailService realEmailService;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML");
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        realEmailService = new EmailService(mailSenderProvider, engine);
        ReflectionTestUtils.setField(realEmailService, "mailEnabled", true);
        ReflectionTestUtils.setField(realEmailService, "allowLocalTestDomains", true);
    }

    @Test
    void invalidRecipientFormats_areBlockedBeforeSmtpDelivery() {
        ReflectionTestUtils.setField(realEmailService, "mailHost", "smtp.gmail.com");
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "noreply@vdigitalspace.com");

        for (String bad : List.of(
                "",
                "   ",
                "not-an-email",
                "missing-domain@",
                "@no-local.com",
                "two..dots@gmail.com",
                "injected@gmail.com\r\nBcc:evil@attacker.com"
        )) {
            realEmailService.sendOrderSuccessEmail(bad, "Customer", new BigDecimal("500.00"), "ORD-BAD", List.of());
        }

        verify(mailSenderProvider, never()).getIfAvailable();
        verify(mailSender, never()).send(any(MimeMessage.class));
        assertThat(EmailAddressValidator.maskForLog("injected@gmail.com\r\nBcc:evil@attacker.com"))
                .doesNotContain("\r")
                .doesNotContain("\n");
    }

    @Test
    void testDomainsLikeVdigitalspaceTest_areBlockedOnExternalSmtp_preventingNxdomainBounces() {
        ReflectionTestUtils.setField(realEmailService, "mailHost", "smtp.gmail.com");
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "noreply@vdigitalspace.com");
        ReflectionTestUtils.setField(realEmailService, "smtpAuthEnabled", true);
        ReflectionTestUtils.setField(realEmailService, "mailUsername", "mailer@vdigitalspace.com");
        ReflectionTestUtils.setField(realEmailService, "mailPassword", "app-pass");

        for (String reserved : List.of(
                "item5_gap_1797929221592@vdigitalspace.test",
                "pm_123@deskforge.test",
                "admin@deskforge.local",
                "user@localhost",
                "bad@domain.invalid",
                "ada@example.com",
                "user@demo.example",
                "noreply@gmail.com",
                "user@placeholder.com",
                "test@domain.com"
        )) {
            realEmailService.sendRefundSuccessEmail(
                    reserved, "Test User", 603, "ORD-603",
                    new BigDecimal("99.99"), "REFUNDED", "rfnd_603", "22 Dec 2026", "Cancelled"
            );
        }

        verify(mailSender, never()).send(any(MimeMessage.class));
        assertThat(EmailAddressValidator.isPlaceholderAddress("item5_gap_1797929221592@vdigitalspace.test")).isTrue();
        assertThat(EmailAddressValidator.isPlaceholderAddress("noreply@gmail.com")).isTrue();
        assertThat(EmailAddressValidator.isPlaceholderAddress("user@demo.example")).isTrue();
        assertThat(EmailAddressValidator.isPlaceholderAddress("real.user@srec.ac.in")).isFalse();
    }

    @Test
    void localMailDevOrMailpitTrap_safelyCapturesTestEmailsOnLocalhostWithoutExternalDns() {
        ReflectionTestUtils.setField(realEmailService, "mailHost", "localhost");
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "");

        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        realEmailService.sendRefundSuccessEmail(
                "local.preview@vdigitalspace.test", "Asha", 406, "ORD-406",
                new BigDecimal("99.99"), "REFUNDED", "rfnd_406", "22 Dec 2026", "Cancelled"
        );

        verify(mailSender).send(mime);
    }

    @Test
    void missingSmtpHostMissingCredentialsOrInvalidSenderDomain_abortSafely() {
        // 1. Missing MAIL_HOST
        ReflectionTestUtils.setField(realEmailService, "mailHost", "");
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "noreply@vdigitalspace.com");
        realEmailService.sendPaymentSuccessEmail("real.customer@gmail.com", "Customer", new BigDecimal("100.00"), "ORD-1");

        // 2. External SMTP with .local sender domain (invalid in prod)
        ReflectionTestUtils.setField(realEmailService, "mailHost", "smtp.gmail.com");
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "noreply@vdigitalspace.local");
        realEmailService.sendPaymentSuccessEmail("real.customer@gmail.com", "Customer", new BigDecimal("100.00"), "ORD-2");

        // 3. External SMTP auth enabled with missing password
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "noreply@vdigitalspace.com");
        ReflectionTestUtils.setField(realEmailService, "smtpAuthEnabled", true);
        ReflectionTestUtils.setField(realEmailService, "mailUsername", "mailer@vdigitalspace.com");
        ReflectionTestUtils.setField(realEmailService, "mailPassword", "");
        realEmailService.sendPaymentSuccessEmail("real.customer@gmail.com", "Customer", new BigDecimal("100.00"), "ORD-3");

        // 4. Missing JavaMailSender bean even when config passes
        ReflectionTestUtils.setField(realEmailService, "mailPassword", "secret");
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);
        realEmailService.sendPaymentSuccessEmail("real.customer@gmail.com", "Customer", new BigDecimal("100.00"), "ORD-4");

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void validExternalConfiguration_dispatchesEmailAndCatchesRuntimeSmtpFailures() {
        ReflectionTestUtils.setField(realEmailService, "mailHost", "smtp.gmail.com");
        ReflectionTestUtils.setField(realEmailService, "fromAddress", "noreply@vdigitalspace.com");
        ReflectionTestUtils.setField(realEmailService, "smtpAuthEnabled", true);
        ReflectionTestUtils.setField(realEmailService, "mailUsername", "mailer@vdigitalspace.com");
        ReflectionTestUtils.setField(realEmailService, "mailPassword", "app-pass");

        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        realEmailService.sendPaymentSuccessEmail("customer@gmail.com", "Asha Rao", new BigDecimal("499.00"), "ORD-REAL-1");
        verify(mailSender).send(mime);

        doThrow(new MailSendException("Simulated SMTP relay outage")).when(mailSender).send(mime);
        assertThatCode(() -> realEmailService.sendOrderStatusEmail(
                "customer@gmail.com", "Asha Rao", "ORD-REAL-1", "CONFIRMED", "CANCELLED", "Customer cancelled"
        )).doesNotThrowAnyException();
    }

    @Test
    void consumerResolvesActualRegisteredEmailForOrderPaymentCancellationAndRefund() {
        NotificationsConsumer consumer = new NotificationsConsumer(repository, mockEmailService, customerLookupClient);
        when(customerLookupClient.findCustomerById("cust-real"))
                .thenReturn(Optional.of(new CustomerProfile("cust-real", "Karthi", "G", "karthi.real@srec.ac.in")));

        // 1. Order confirmation where event omitted customer email
        consumer.consumeOrderConfirmationNotifications(
                new OrderConfirmation("ORD-R1", new BigDecimal("1200.00"), PaymentMethod.RAZORPAY,
                        new Customer("cust-real", "Karthi", "G", null), List.of(), 901),
                "cid-1"
        );
        verify(mockEmailService).sendOrderSuccessEmail(
                eq("karthi.real@srec.ac.in"), eq("Karthi G"), eq(new BigDecimal("1200.00")), eq("ORD-R1"), any());

        // 2. Payment success where event omitted customer email
        consumer.consumePaymentNotification(
                new PaymentConfirmation("ORD-R1", new BigDecimal("1200.00"), PaymentMethod.RAZORPAY,
                        "V DigitaL SpacE", "Customer", "", 901, "cust-real", "SUCCEEDED", null, "pay_1"),
                "cid-2"
        );
        verify(mockEmailService).sendPaymentSuccessEmail(
                eq("karthi.real@srec.ac.in"), eq("Karthi G"), eq(new BigDecimal("1200.00")), eq("ORD-R1"));

        // 3. Cancellation status update where event omitted customer email
        consumer.consumeOrderStatusUpdate(
                new OrderStatusEvent(901, "ORD-R1", "cust-real", "", "", "",
                        "CONFIRMED", "CANCELLED", new BigDecimal("1200.00"), "Changed mind", LocalDateTime.now()),
                "cid-3"
        );
        verify(mockEmailService).sendOrderStatusEmail(
                eq("karthi.real@srec.ac.in"), eq("Karthi G"), eq("ORD-R1"), eq("CONFIRMED"), eq("CANCELLED"), eq("Changed mind"));

        // 4. Refund processed where event omitted customer email
        when(repository.existsByDedupeKey("REFUNDED:901:rfnd_r1:CUSTOMER")).thenReturn(false);
        when(repository.existsByDedupeKey("REFUNDED:901:rfnd_r1:ADMIN")).thenReturn(false);
        consumer.consumePaymentNotification(
                new PaymentConfirmation("ORD-R1", new BigDecimal("1200.00"), PaymentMethod.RAZORPAY,
                        "", "", "", 901, "cust-real", "REFUNDED", "Cancelled", "rfnd_r1", "rfnd_r1", "2026-12-22T16:30:00"),
                "cid-4"
        );
        verify(mockEmailService).sendRefundSuccessEmail(
                eq("karthi.real@srec.ac.in"), eq("Karthi G"), eq(901), eq("ORD-R1"),
                eq(new BigDecimal("1200.00")), eq("REFUNDED"), eq("rfnd_r1"), any(), eq("Cancelled"));

        // 5. Email templates render V DigitaL SpacE branding and INR currency
        String orderHtml = realEmailService.renderTemplate("order-confirmation.html",
                java.util.Map.of("customerName", "Karthi G", "orderReference", "ORD-R1",
                        "totalAmount", new BigDecimal("1200.00"), "products", List.of()));
        String payHtml = realEmailService.renderTemplate("payment-confirmation.html",
                java.util.Map.of("customerName", "Karthi G", "orderReference", "ORD-R1",
                        "amount", new BigDecimal("1200.00")));
        String payFailHtml = realEmailService.renderTemplate("payment-failed.html",
                java.util.Map.of("customerName", "Karthi G", "orderReference", "ORD-R1",
                        "amount", new BigDecimal("1200.00"), "reason", "Declined"));
        assertThat(orderHtml).contains("V DigitaL SpacE").contains("INR 1200.00");
        assertThat(payHtml).contains("V DigitaL SpacE").contains("INR 1200.00");
        assertThat(payFailHtml).contains("Payment Failed").contains("INR 1200.00");
    }
}
