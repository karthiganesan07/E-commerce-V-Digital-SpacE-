package in.pandac.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.notification.NotificationProducer;
import in.pandac.ecommerce.notification.PaymentNotificationRequest;
import in.pandac.ecommerce.payment.OfficialRazorpayGateway;
import in.pandac.ecommerce.payment.OrderIntegrationClient;
import in.pandac.ecommerce.payment.Payment;
import in.pandac.ecommerce.payment.PaymentMapper;
import in.pandac.ecommerce.payment.PaymentMethod;
import in.pandac.ecommerce.payment.PaymentRepository;
import in.pandac.ecommerce.payment.PaymentStatus;
import in.pandac.ecommerce.payment.RazorpayGateway;
import in.pandac.ecommerce.payment.RazorpayService;
import in.pandac.ecommerce.payment.RazorpayWebhookEvent;
import in.pandac.ecommerce.payment.RazorpayWebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RazorpayWebhookItem4Test {

    private static final String WH_SECRET = "dedicated_item4_webhook_secret";

    @Mock private PaymentRepository paymentRepository;
    @Mock private RazorpayWebhookEventRepository webhookEventRepository;
    @Mock private RazorpayGateway razorpayGateway;
    @Mock private OrderIntegrationClient orderClient;
    @Mock private NotificationProducer notificationProducer;

    private RazorpayService service;

    @BeforeEach
    void setUp() {
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_item4");
        props.setKeySecret("different_api_key_secret");
        props.setWebhookSecret(WH_SECRET);
        props.setMode("TEST");
        service = new RazorpayService(
                paymentRepository,
                webhookEventRepository,
                new PaymentMapper(),
                props,
                razorpayGateway,
                orderClient,
                notificationProducer,
                new ObjectMapper()
        );
    }

    private Payment paidPayment(int id, int orderId, PaymentStatus status, String rzpPayId, String refundId) {
        return Payment.builder()
                .id(id)
                .orderId(orderId)
                .orderReference("ORD-" + orderId)
                .customerId("cust-item4")
                .amount(new BigDecimal("199.00"))
                .currency("INR")
                .paymentMethod(PaymentMethod.RAZORPAY)
                .status(status)
                .providerName("RAZORPAY")
                .transactionId(rzpPayId)
                .razorpayOrderId("order_" + orderId)
                .razorpayPaymentId(rzpPayId)
                .refundId(refundId)
                .createdDate(LocalDateTime.now())
                .build();
    }

    private static String hmacSha256(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void missingWebhookSecret_failsClosedEvenWhenKeySecretPresent() throws Exception {
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_item4");
        props.setKeySecret("api_secret_only");
        props.setWebhookSecret("");
        props.setMode("TEST");
        var realGateway = new OfficialRazorpayGateway(props);
        var realService = new RazorpayService(
                paymentRepository, webhookEventRepository, new PaymentMapper(),
                props, realGateway, orderClient, notificationProducer, new ObjectMapper()
        );

        String payload = "{\"event\":\"refund.processed\",\"payload\":{}}";
        String sig = hmacSha256(payload, "api_secret_only");

        assertThatThrownBy(() -> realService.processWebhook(payload, sig, "evt-missing"))
                .isInstanceOf(UnauthorizedException.class);
        verify(webhookEventRepository, never()).saveAndFlush(any());
    }

    @Test
    void emptyAndMalformedPayloads_areRejectedSafely() {
        assertThatThrownBy(() -> service.processWebhook("   ", "sig", "evt-empty"))
                .isInstanceOf(BusinessException.class);

        when(razorpayGateway.verifyWebhookSignature("{not-json", "valid")).thenReturn(true);
        assertThatThrownBy(() -> service.processWebhook("{not-json", "valid", "evt-badjson"))
                .isInstanceOf(BusinessException.class);
        verify(webhookEventRepository, never()).saveAndFlush(any());
    }

    @Test
    void outOfOrderRefundCreatedAndFailedAfterRefunded_neverDowngrade() {
        Payment alreadyRefunded = paidPayment(10, 406, PaymentStatus.REFUNDED, "pay_406", "rfnd_406");
        alreadyRefunded.setRefundStatus("PROCESSED");
        alreadyRefunded.setRefundedAt(LocalDateTime.now());

        String createdPayload = """
                {"event":"refund.created","created_at":1700000100,"payload":{"refund":{"entity":{"id":"rfnd_406","payment_id":"pay_406","amount":19900,"currency":"INR"}}}}
                """.trim();
        when(razorpayGateway.verifyWebhookSignature(createdPayload, "sig")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-late-created")).thenReturn(false);
        when(webhookEventRepository.saveAndFlush(any(RazorpayWebhookEvent.class))).thenAnswer(i -> i.getArgument(0));
        when(paymentRepository.findByRazorpayPaymentId("pay_406")).thenReturn(Optional.of(alreadyRefunded));

        service.processWebhook(createdPayload, "sig", "evt-late-created");
        assertThat(alreadyRefunded.getStatus()).isEqualTo(PaymentStatus.REFUNDED);

        String failedPayload = """
                {"event":"refund.failed","created_at":1700000101,"payload":{"refund":{"entity":{"id":"rfnd_406","payment_id":"pay_406","amount":19900,"error_description":"Stale fail"}}}}
                """.trim();
        when(razorpayGateway.verifyWebhookSignature(failedPayload, "sig")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-late-failed")).thenReturn(false);

        service.processWebhook(failedPayload, "sig", "evt-late-failed");
        assertThat(alreadyRefunded.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(orderClient, never()).notifyPaymentResult(any(), any(), any(), any());
        verify(notificationProducer, never()).sendNotification(any());
    }

    @Test
    void outOfOrderRefundCreatedAfterRefundFailed_doesNotDowngradeToProcessing() {
        Payment failed = paidPayment(11, 407, PaymentStatus.REFUND_FAILED, "pay_407", "rfnd_407");
        failed.setRefundStatus("FAILED");
        failed.setRefundError("Gateway declined");

        String createdPayload = """
                {"event":"refund.created","created_at":1700000102,"payload":{"refund":{"entity":{"id":"rfnd_407","payment_id":"pay_407","amount":19900,"currency":"INR"}}}}
                """.trim();
        when(razorpayGateway.verifyWebhookSignature(createdPayload, "sig")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-oo-created")).thenReturn(false);
        when(webhookEventRepository.saveAndFlush(any(RazorpayWebhookEvent.class))).thenAnswer(i -> i.getArgument(0));
        when(paymentRepository.findByRazorpayPaymentId("pay_407")).thenReturn(Optional.of(failed));

        service.processWebhook(createdPayload, "sig", "evt-oo-created");

        assertThat(failed.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
        verify(orderClient, never()).notifyPaymentResult(any(), eq("REFUND_PROCESSING"), any(), any());
        verify(notificationProducer, never()).sendNotification(any());
    }

    @Test
    void refundProcessedWebhook_fallsBackToRefundIdLookup_andPublishesRefundMetadata() {
        Payment pending = paidPayment(12, 408, PaymentStatus.REFUND_PENDING, "pay_408", "rfnd_lookup_408");
        String payload = """
                {"event":"refund.processed","created_at":1700000200,"payload":{"refund":{"entity":{"id":"rfnd_lookup_408","amount":19900,"currency":"INR","status":"processed"}}}}
                """.trim();
        when(razorpayGateway.verifyWebhookSignature(payload, "sig")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-rfnd-lookup")).thenReturn(false);
        when(webhookEventRepository.saveAndFlush(any(RazorpayWebhookEvent.class))).thenAnswer(i -> i.getArgument(0));
        when(paymentRepository.findByRefundId("rfnd_lookup_408")).thenReturn(Optional.of(pending));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        var ack = service.processWebhook(payload, "sig", "evt-rfnd-lookup");

        assertThat(ack.status()).isEqualTo("processed");
        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(orderClient).notifyPaymentResult(408, "REFUNDED", 12, "rfnd_lookup_408");
        verify(razorpayGateway, never()).refundPayment(anyString(), anyLong(), anyString(), anyString());

        ArgumentCaptor<PaymentNotificationRequest> captor = ArgumentCaptor.forClass(PaymentNotificationRequest.class);
        verify(notificationProducer).sendNotification(captor.capture());
        assertThat(captor.getValue().paymentStatus()).isEqualTo("REFUNDED");
        assertThat(captor.getValue().refundId()).isEqualTo("rfnd_lookup_408");
        assertThat(captor.getValue().refundDate()).isNotBlank();
    }

    @Test
    void validWebhookSignature_withLongEventId_hashesKeyAndStoresSafely() {
        String payload = """
                {"event":"refund.processed","created_at":1700000300,"payload":{"refund":{"entity":{"id":"rfnd_x","payment_id":"pay_none","amount":1000}}}}
                """.trim();
        String veryLongEventId = "evt_" + "a".repeat(200);
        when(razorpayGateway.verifyWebhookSignature(payload, "sig")).thenReturn(true);
        when(webhookEventRepository.existsById(anyString())).thenReturn(false);
        when(paymentRepository.findByRazorpayPaymentId("pay_none")).thenReturn(Optional.empty());
        when(paymentRepository.findByRefundId("rfnd_x")).thenReturn(Optional.empty());

        ArgumentCaptor<RazorpayWebhookEvent> eventCaptor = ArgumentCaptor.forClass(RazorpayWebhookEvent.class);
        when(webhookEventRepository.saveAndFlush(eventCaptor.capture())).thenAnswer(i -> i.getArgument(0));

        service.processWebhook(payload, "sig", veryLongEventId);

        assertThat(eventCaptor.getValue().getEventKey()).hasSize(64);
    }
}
