package in.pandac.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.razorpay.Utils;
import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.notification.NotificationProducer;
import in.pandac.ecommerce.payment.OrderIntegrationClient;
import in.pandac.ecommerce.payment.OrderIntegrationClient.OrderSummary;
import in.pandac.ecommerce.payment.Payment;
import in.pandac.ecommerce.payment.PaymentMapper;
import in.pandac.ecommerce.payment.PaymentMethod;
import in.pandac.ecommerce.payment.PaymentRepository;
import in.pandac.ecommerce.payment.PaymentResponse;
import in.pandac.ecommerce.payment.PaymentStatus;
import in.pandac.ecommerce.payment.RazorpayDtos.CreateRazorpayOrderRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.CreateRazorpayOrderResponse;
import in.pandac.ecommerce.payment.RazorpayDtos.FailRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.RetryRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.VerifyRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.WebhookAckResponse;
import in.pandac.ecommerce.payment.RazorpayGateway;
import in.pandac.ecommerce.payment.RazorpayGateway.RazorpayOrderResult;
import in.pandac.ecommerce.payment.RazorpayGateway.RazorpayPaymentDetails;
import in.pandac.ecommerce.payment.RazorpayService;
import in.pandac.ecommerce.payment.RazorpayWebhookEvent;
import in.pandac.ecommerce.payment.RazorpayWebhookEventRepository;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RazorpayPaymentFlowTest {

    private static final String TEST_KEY_ID = "rzp_test_unitcheck123";
    private static final String TEST_SECRET = "unit_test_secret_not_real";

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private RazorpayWebhookEventRepository webhookEventRepository;
    @Mock
    private RazorpayGateway razorpayGateway;
    @Mock
    private OrderIntegrationClient orderClient;
    @Mock
    private NotificationProducer notificationProducer;

    private RazorpayProperties properties;
    private RazorpayService service;

    @BeforeEach
    void setUp() {
        properties = new RazorpayProperties();
        properties.setKeyId(TEST_KEY_ID);
        properties.setKeySecret(TEST_SECRET);
        properties.setWebhookSecret(TEST_SECRET);
        properties.setCurrency("INR");
        properties.setMode("TEST");

        service = new RazorpayService(
                paymentRepository,
                webhookEventRepository,
                new PaymentMapper(),
                properties,
                razorpayGateway,
                orderClient,
                notificationProducer,
                new ObjectMapper()
        );
    }

    private OrderSummary sampleOrder(String customerId, String status, String total) {
        return new OrderSummary(101, "ORD-2026-101", new BigDecimal(total), "RAZORPAY", status, customerId, null);
    }

    private Payment samplePendingPayment(String customerId, String total, String rzpOrderId) {
        return Payment.builder()
                .id(77)
                .orderId(101)
                .orderReference("ORD-2026-101")
                .customerId(customerId)
                .amount(new BigDecimal(total))
                .currency("INR")
                .paymentMethod(PaymentMethod.RAZORPAY)
                .status(PaymentStatus.PENDING)
                .providerName("RAZORPAY")
                .razorpayOrderId(rzpOrderId)
                .transactionId("RZP-ORD-" + rzpOrderId)
                .createdDate(LocalDateTime.now())
                .build();
    }

    private static String hmacSha256(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void successfulPayment_createsOrderFromTrustedTotal_andVerifiesRealSignature() throws Exception {
        when(orderClient.fetchOrder(101, "cust-1", "CUSTOMER"))
                .thenReturn(sampleOrder("cust-1", "PENDING", "2999.50"));
        when(paymentRepository.existsByOrderIdAndStatusIn(eq(101), any())).thenReturn(false);
        when(paymentRepository.findTopByOrderIdAndStatusOrderByIdDesc(101, PaymentStatus.PENDING)).thenReturn(Optional.empty());
        when(razorpayGateway.createOrder(299950L, "INR", "ORD-2026-101", 101, "cust-1"))
                .thenReturn(new RazorpayOrderResult("order_rzp_101", 299950L, "INR", "created"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(77);
            return p;
        });

        CreateRazorpayOrderResponse created = service.createRazorpayOrder(
                new CreateRazorpayOrderRequest(101, "idem-rzp-1"), null, "cust-1", "CUSTOMER"
        );

        assertThat(created.amountInPaise()).isEqualTo(299950L);
        assertThat(created.currency()).isEqualTo("INR");
        assertThat(created.keyId()).isEqualTo(TEST_KEY_ID);
        assertThat(created.mode()).isEqualTo("TEST");
        assertThat(created.razorpayOrderId()).isEqualTo("order_rzp_101");

        String rzpPaymentId = "pay_rzp_valid_1";
        String validSig = hmacSha256("order_rzp_101|" + rzpPaymentId, TEST_SECRET);

        JSONObject sdkPayload = new JSONObject()
                .put("razorpay_order_id", "order_rzp_101")
                .put("razorpay_payment_id", rzpPaymentId)
                .put("razorpay_signature", validSig);
        assertThat(Utils.verifyPaymentSignature(sdkPayload, TEST_SECRET)).isTrue();

        Payment storedPending = samplePendingPayment("cust-1", "2999.50", "order_rzp_101");
        when(paymentRepository.findByRazorpayOrderId("order_rzp_101")).thenReturn(Optional.of(storedPending));
        when(paymentRepository.findByRazorpayPaymentId(rzpPaymentId)).thenReturn(Optional.empty());
        when(razorpayGateway.verifyPaymentSignature("order_rzp_101", rzpPaymentId, validSig)).thenReturn(true);
        when(razorpayGateway.fetchPayment(rzpPaymentId)).thenReturn(
                new RazorpayPaymentDetails(rzpPaymentId, "order_rzp_101", 299950L, "INR", "captured", true)
        );

        PaymentResponse verified = service.verifyAndCompletePayment(
                new VerifyRazorpayPaymentRequest(101, "order_rzp_101", rzpPaymentId, validSig),
                "cust-1",
                "CUSTOMER"
        );

        assertThat(verified.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(verified.razorpayPaymentId()).isEqualTo(rzpPaymentId);
        assertThat(verified.currency()).isEqualTo("INR");
        verify(orderClient).notifyPaymentResult(eq(101), eq("SUCCEEDED"), eq(77), anyString());
        verify(notificationProducer).sendNotification(any());
    }

    @Test
    void failedPayment_recordsFailedStatus_andTriggersOrderStockCompensation() {
        Payment pending = samplePendingPayment("cust-1", "1500.00", "order_rzp_fail");
        when(paymentRepository.findByRazorpayOrderId("order_rzp_fail")).thenReturn(Optional.of(pending));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse res = service.recordFailedPayment(
                new FailRazorpayPaymentRequest(101, "order_rzp_fail", "pay_fail_1", "BAD_REQUEST_ERROR", "Card declined"),
                "cust-1",
                "CUSTOMER"
        );

        assertThat(res.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(res.failureReason()).contains("Card declined");
        verify(orderClient).notifyPaymentResult(eq(101), eq("FAILED"), eq(77), anyString());
        verify(notificationProducer).sendNotification(any());
    }

    @Test
    void invalidSignature_isRejected_andNeverConfirmsOrder() throws Exception {
        Payment pending = samplePendingPayment("cust-1", "1500.00", "order_rzp_sig");
        when(paymentRepository.findByRazorpayOrderId("order_rzp_sig")).thenReturn(Optional.of(pending));
        when(orderClient.fetchOrder(101, "cust-1", "CUSTOMER"))
                .thenReturn(sampleOrder("cust-1", "PENDING", "1500.00"));
        when(razorpayGateway.verifyPaymentSignature("order_rzp_sig", "pay_fake_1", "forged_signature"))
                .thenReturn(false);

        assertThatThrownBy(() -> service.verifyAndCompletePayment(
                new VerifyRazorpayPaymentRequest(101, "order_rzp_sig", "pay_fake_1", "forged_signature"),
                "cust-1",
                "CUSTOMER"
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getMsg())
                        .contains("Invalid Razorpay payment signature"));

        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(razorpayGateway, never()).fetchPayment(anyString());
        verify(orderClient, never()).notifyPaymentResult(any(), eq("SUCCEEDED"), any(), any());
    }

    @Test
    void duplicateCallback_returnsIdempotently_withoutDuplicateOrderSync() {
        Payment succeeded = samplePendingPayment("cust-1", "1500.00", "order_rzp_dup");
        succeeded.setStatus(PaymentStatus.SUCCEEDED);
        succeeded.setRazorpayPaymentId("pay_dup_1");
        succeeded.setTransactionId("pay_dup_1");

        when(paymentRepository.findByRazorpayOrderId("order_rzp_dup")).thenReturn(Optional.of(succeeded));

        PaymentResponse replay = service.verifyAndCompletePayment(
                new VerifyRazorpayPaymentRequest(101, "order_rzp_dup", "pay_dup_1", "any_sig"),
                "cust-1",
                "CUSTOMER"
        );

        assertThat(replay.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(razorpayGateway, never()).fetchPayment(anyString());
        verify(orderClient, never()).notifyPaymentResult(any(), any(), any(), any());

        assertThatThrownBy(() -> service.verifyAndCompletePayment(
                new VerifyRazorpayPaymentRequest(101, "order_rzp_dup", "pay_other_2", "any_sig"),
                "cust-1",
                "CUSTOMER"
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void duplicateWebhookAndInvalidWebhookSignature_areHandledSecurely() throws Exception {
        String payload = """
                {"event":"payment.captured","created_at":1700000000,"payload":{"payment":{"entity":{"id":"pay_wh_1","order_id":"order_wh_1","amount":150000,"currency":"INR","status":"captured"}}}}
                """.trim();
        String sig = hmacSha256(payload, TEST_SECRET);
        assertThat(Utils.verifyWebhookSignature(payload, sig, TEST_SECRET)).isTrue();

        when(razorpayGateway.verifyWebhookSignature(payload, "bad-sig")).thenReturn(false);
        assertThatThrownBy(() -> service.processWebhook(payload, "bad-sig", "evt-1"))
                .isInstanceOf(UnauthorizedException.class);

        when(razorpayGateway.verifyWebhookSignature(payload, sig)).thenReturn(true);
        when(webhookEventRepository.existsById("evt-1")).thenReturn(false);
        Payment pending = samplePendingPayment("cust-1", "1500.00", "order_wh_1");
        when(paymentRepository.findByRazorpayOrderId("order_wh_1")).thenReturn(Optional.of(pending));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(webhookEventRepository.saveAndFlush(any(RazorpayWebhookEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookAckResponse firstAck = service.processWebhook(payload, sig, "evt-1");
        assertThat(firstAck.status()).isEqualTo("processed");
        verify(orderClient, times(1)).notifyPaymentResult(eq(101), eq("SUCCEEDED"), eq(77), anyString());

        when(webhookEventRepository.existsById("evt-1")).thenReturn(true);
        WebhookAckResponse secondAck = service.processWebhook(payload, sig, "evt-1");
        assertThat(secondAck.status()).isEqualTo("duplicate_ignored");
        verify(orderClient, times(1)).notifyPaymentResult(eq(101), eq("SUCCEEDED"), eq(77), anyString());
    }

    @Test
    void orderAmountMismatch_rejectsVerificationAndMarksPaymentFailed() {
        Payment pending = samplePendingPayment("cust-1", "1500.00", "order_rzp_amt");
        when(paymentRepository.findByRazorpayOrderId("order_rzp_amt")).thenReturn(Optional.of(pending));
        when(orderClient.fetchOrder(101, "cust-1", "CUSTOMER"))
                .thenReturn(sampleOrder("cust-1", "PENDING", "2000.00"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.verifyAndCompletePayment(
                new VerifyRazorpayPaymentRequest(101, "order_rzp_amt", "pay_amt_1", "sig_1"),
                "cust-1",
                "CUSTOMER"
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getMsg())
                        .contains("Order amount mismatch"));

        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(orderClient, never()).notifyPaymentResult(any(), eq("SUCCEEDED"), any(), any());

        Payment pending2 = samplePendingPayment("cust-1", "1500.00", "order_rzp_amt2");
        when(paymentRepository.findByRazorpayOrderId("order_rzp_amt2")).thenReturn(Optional.of(pending2));
        when(orderClient.fetchOrder(101, "cust-1", "CUSTOMER"))
                .thenReturn(sampleOrder("cust-1", "PENDING", "1500.00"));
        when(razorpayGateway.verifyPaymentSignature("order_rzp_amt2", "pay_amt_2", "sig_2")).thenReturn(true);
        when(razorpayGateway.fetchPayment("pay_amt_2")).thenReturn(
                new RazorpayPaymentDetails("pay_amt_2", "order_rzp_amt2", 10000L, "INR", "captured", true)
        );

        assertThatThrownBy(() -> service.verifyAndCompletePayment(
                new VerifyRazorpayPaymentRequest(101, "order_rzp_amt2", "pay_amt_2", "sig_2"),
                "cust-1",
                "CUSTOMER"
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getMsg())
                        .contains("consistency checks"));
        assertThat(pending2.getStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void unauthorizedAndCrossCustomerVerification_throwUnauthorizedOrForbidden() {
        assertThatThrownBy(() -> service.createRazorpayOrder(
                new CreateRazorpayOrderRequest(101, null), null, "", "CUSTOMER"
        )).isInstanceOf(UnauthorizedException.class);

        when(orderClient.fetchOrder(101, "cust-2", "CUSTOMER"))
                .thenReturn(sampleOrder("cust-1", "PENDING", "1500.00"));
        assertThatThrownBy(() -> service.createRazorpayOrder(
                new CreateRazorpayOrderRequest(101, null), null, "cust-2", "CUSTOMER"
        )).isInstanceOf(ForbiddenException.class);

        Payment pending = samplePendingPayment("cust-1", "1500.00", "order_rzp_priv");
        lenient().when(paymentRepository.findByRazorpayOrderId("order_rzp_priv")).thenReturn(Optional.of(pending));
        assertThatThrownBy(() -> service.verifyAndCompletePayment(
                new VerifyRazorpayPaymentRequest(101, "order_rzp_priv", "pay_1", "sig_1"),
                "cust-2",
                "CUSTOMER"
        )).isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> service.recordFailedPayment(
                new FailRazorpayPaymentRequest(101, "order_rzp_priv", null, "ERR", "desc"),
                "cust-2",
                "CUSTOMER"
        )).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void retryPayment_preparesOrderAndCreatesFreshRazorpayOrder() {
        when(orderClient.prepareOrderForPayment(101, "cust-1", "CUSTOMER"))
                .thenReturn(sampleOrder("cust-1", "PENDING", "2999.50"));
        when(orderClient.fetchOrder(101, "cust-1", "CUSTOMER"))
                .thenReturn(sampleOrder("cust-1", "PENDING", "2999.50"));
        when(paymentRepository.existsByOrderIdAndStatusIn(eq(101), any())).thenReturn(false);
        when(paymentRepository.findTopByOrderIdAndStatusOrderByIdDesc(101, PaymentStatus.PENDING)).thenReturn(Optional.empty());
        when(razorpayGateway.createOrder(anyLong(), eq("INR"), eq("ORD-2026-101"), eq(101), eq("cust-1")))
                .thenReturn(new RazorpayOrderResult("order_rzp_retry_2", 299950L, "INR", "created"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(88);
            return p;
        });

        CreateRazorpayOrderResponse retried = service.retryPayment(
                new RetryRazorpayPaymentRequest(101, "idem-retry-2"),
                null,
                "cust-1",
                "CUSTOMER"
        );

        assertThat(retried.razorpayOrderId()).isEqualTo("order_rzp_retry_2");
        assertThat(retried.paymentId()).isEqualTo(88);
        verify(orderClient).prepareOrderForPayment(101, "cust-1", "CUSTOMER");
    }

    @Test
    void webhookSignedWithKeySecretInsteadOfDedicatedWebhookSecret_isRejectedByOfficialGateway() throws Exception {
        RazorpayProperties isolated = new RazorpayProperties();
        isolated.setKeyId(TEST_KEY_ID);
        isolated.setKeySecret("api_key_secret_abc");
        isolated.setWebhookSecret("dedicated_wh_secret_xyz");
        isolated.setMode("TEST");
        var realGateway = new in.pandac.ecommerce.payment.OfficialRazorpayGateway(isolated);

        String payload = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_1\"}}}}";
        String wrongSig = hmacSha256(payload, "api_key_secret_abc");
        String rightSig = hmacSha256(payload, "dedicated_wh_secret_xyz");

        assertThat(realGateway.verifyWebhookSignature(payload, wrongSig)).isFalse();
        assertThat(realGateway.verifyWebhookSignature(payload, rightSig)).isTrue();

        isolated.setWebhookSecret("");
        assertThat(realGateway.verifyWebhookSignature(payload, wrongSig)).isFalse();
    }

    @Test
    void webhookAmountMismatchAndRefundFailedEvents_areHandledSafely() {
        String mismatchPayload = """
                {"event":"payment.captured","created_at":1700000001,"payload":{"payment":{"entity":{"id":"pay_mm_1","order_id":"order_mm_1","amount":10000,"currency":"INR","status":"captured"}}}}
                """.trim();
        Payment pending = samplePendingPayment("cust-1", "1500.00", "order_mm_1");
        when(razorpayGateway.verifyWebhookSignature(mismatchPayload, "sig-ok")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-mm-1")).thenReturn(false);
        when(paymentRepository.findByRazorpayOrderId("order_mm_1")).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> service.processWebhook(mismatchPayload, "sig-ok", "evt-mm-1"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getMsg()).contains("mismatch"));
        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(webhookEventRepository, never()).saveAndFlush(any());

        String refundFailPayload = """
                {"event":"refund.failed","created_at":1700000002,"payload":{"refund":{"entity":{"id":"rfnd_f_1","payment_id":"pay_rf_1","amount":150000,"error_description":"Gateway rejected refund"}}}}
                """.trim();
        Payment paid = samplePendingPayment("cust-1", "1500.00", "order_rf_1");
        paid.setStatus(PaymentStatus.REFUND_PENDING);
        paid.setRazorpayPaymentId("pay_rf_1");
        when(razorpayGateway.verifyWebhookSignature(refundFailPayload, "sig-ok")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-rf-fail-1")).thenReturn(false);
        when(paymentRepository.findByRazorpayPaymentId("pay_rf_1")).thenReturn(Optional.of(paid));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(webhookEventRepository.saveAndFlush(any(RazorpayWebhookEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookAckResponse ack = service.processWebhook(refundFailPayload, "sig-ok", "evt-rf-fail-1");
        assertThat(ack.status()).isEqualTo("processed");
        assertThat(paid.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
        verify(orderClient).notifyPaymentResult(eq(101), eq("REFUND_FAILED"), eq(77), eq("Gateway rejected refund"));
    }

    @Test
    void failedRetryAfterSucceededPayment_preservesAuditRecordWithoutDowngradingOrderOrRefunding() {
        Payment staleAttempt = samplePendingPayment("cust-1", "99.99", "order_rzp_stale");
        staleAttempt.setId(504);
        staleAttempt.setOrderId(454);
        when(paymentRepository.findByRazorpayOrderId("order_rzp_stale")).thenReturn(Optional.of(staleAttempt));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.existsByOrderIdAndIdNotAndStatusIn(eq(454), eq(504), any())).thenReturn(true);

        PaymentResponse res = service.recordFailedPayment(
                new FailRazorpayPaymentRequest(454, "order_rzp_stale", "pay_stale_fail", "BAD_REQUEST_ERROR", "International card blocked"),
                "cust-1",
                "CUSTOMER"
        );

        assertThat(res.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(res.refundId()).isNull();
        assertThat(res.refundStatus()).isNull();
        verify(orderClient, never()).notifyPaymentResult(eq(454), eq("FAILED"), any(), any());
        verify(razorpayGateway, never()).refundPayment(anyString(), anyLong(), anyString(), anyString());
    }

    @Test
    void outOfOrderWebhooks_neverDowngradeOrDoubleSettleAlreadyPaidOrder() {
        // 1. Out-of-order payment.failed webhook on a PENDING row when another row for the order is already SUCCEEDED
        String failPayload = """
                {"event":"payment.failed","created_at":1700000010,"payload":{"payment":{"entity":{"id":"pay_oo_fail","order_id":"order_oo_1","amount":9999,"currency":"INR","error_code":"BAD_REQUEST_ERROR","error_description":"Declined"}}}}
                """.trim();
        Payment attempt1 = samplePendingPayment("cust-1", "99.99", "order_oo_1");
        attempt1.setId(504);
        attempt1.setOrderId(454);
        when(razorpayGateway.verifyWebhookSignature(failPayload, "sig-ok")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-oo-fail")).thenReturn(false);
        when(paymentRepository.findByRazorpayOrderId("order_oo_1")).thenReturn(Optional.of(attempt1));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.existsByOrderIdAndIdNotAndStatusIn(eq(454), eq(504), any())).thenReturn(true);
        when(webhookEventRepository.saveAndFlush(any(RazorpayWebhookEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookAckResponse failAck = service.processWebhook(failPayload, "sig-ok", "evt-oo-fail");
        assertThat(failAck.status()).isEqualTo("processed");
        assertThat(attempt1.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(orderClient, never()).notifyPaymentResult(eq(454), eq("FAILED"), any(), any());

        // 2. Duplicate payment.captured webhook on a second attempt when order already has a settled payment
        String capPayload = """
                {"event":"payment.captured","created_at":1700000011,"payload":{"payment":{"entity":{"id":"pay_oo_dup","order_id":"order_oo_2","amount":9999,"currency":"INR","status":"captured"}}}}
                """.trim();
        Payment attempt2 = samplePendingPayment("cust-1", "99.99", "order_oo_2");
        attempt2.setId(506);
        attempt2.setOrderId(454);
        when(razorpayGateway.verifyWebhookSignature(capPayload, "sig-ok")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-oo-dup")).thenReturn(false);
        when(paymentRepository.findByRazorpayOrderId("order_oo_2")).thenReturn(Optional.of(attempt2));
        when(paymentRepository.existsByOrderIdAndIdNotAndStatusIn(eq(454), eq(506), any())).thenReturn(true);

        WebhookAckResponse dupAck = service.processWebhook(capPayload, "sig-ok", "evt-oo-dup");
        assertThat(dupAck.status()).isEqualTo("processed");
        assertThat(attempt2.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(orderClient, never()).notifyPaymentResult(eq(454), eq("SUCCEEDED"), eq(506), anyString());
        verify(razorpayGateway, never()).refundPayment(anyString(), anyLong(), anyString(), anyString());
    }

    @Test
    void verifyAndCompletePayment_rejectsSecondAttemptWhenOrderAlreadyPaidByAnotherPayment() {
        Payment attempt2 = samplePendingPayment("cust-1", "99.99", "order_second");
        attempt2.setId(506);
        attempt2.setOrderId(454);
        when(paymentRepository.findByRazorpayOrderId("order_second")).thenReturn(Optional.of(attempt2));
        when(paymentRepository.existsByOrderIdAndIdNotAndStatusIn(eq(454), eq(506), any())).thenReturn(true);

        assertThatThrownBy(() -> service.verifyAndCompletePayment(
                new VerifyRazorpayPaymentRequest(454, "order_second", "pay_second", "sig"),
                "cust-1",
                "CUSTOMER"
        )).isInstanceOf(ConflictException.class);

        verify(orderClient, never()).notifyPaymentResult(eq(454), any(), eq(506), any());
        verify(razorpayGateway, never()).refundPayment(anyString(), anyLong(), anyString(), anyString());
    }

    @Test
    void createRazorpayOrder_blocksWhenOrderAlreadyHasSettledOrRefundedPayment() {
        when(orderClient.fetchOrder(454, "cust-1", "CUSTOMER"))
                .thenReturn(new OrderSummary(454, "ORD-454", new BigDecimal("99.99"), "RAZORPAY", "PENDING", "cust-1", null));
        when(paymentRepository.existsByOrderIdAndStatusIn(eq(454), any())).thenReturn(true);

        assertThatThrownBy(() -> service.createRazorpayOrder(
                new CreateRazorpayOrderRequest(454, null), null, "cust-1", "CUSTOMER"
        )).isInstanceOf(ConflictException.class);

        verify(razorpayGateway, never()).createOrder(anyLong(), anyString(), anyString(), any(), any());
    }
}
