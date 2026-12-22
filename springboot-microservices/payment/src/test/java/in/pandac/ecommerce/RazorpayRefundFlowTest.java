package in.pandac.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.notification.NotificationProducer;
import in.pandac.ecommerce.payment.OrderIntegrationClient;
import in.pandac.ecommerce.payment.Payment;
import in.pandac.ecommerce.payment.PaymentMapper;
import in.pandac.ecommerce.payment.PaymentMethod;
import in.pandac.ecommerce.payment.PaymentProvider;
import in.pandac.ecommerce.payment.PaymentRepository;
import in.pandac.ecommerce.payment.PaymentResponse;
import in.pandac.ecommerce.payment.PaymentService;
import in.pandac.ecommerce.payment.PaymentStatus;
import in.pandac.ecommerce.payment.RazorpayGateway;
import in.pandac.ecommerce.payment.RazorpayGateway.RazorpayPaymentDetails;
import in.pandac.ecommerce.payment.RazorpayGateway.RazorpayRefundResult;
import in.pandac.ecommerce.payment.RazorpayService;
import in.pandac.ecommerce.payment.RazorpayWebhookEvent;
import in.pandac.ecommerce.payment.RazorpayWebhookEventRepository;
import in.pandac.ecommerce.payment.SimulatedPaymentProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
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
class RazorpayRefundFlowTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private NotificationProducer notificationProducer;
    @Mock
    private RazorpayGateway razorpayGateway;
    @Mock
    private ObjectProvider<RazorpayGateway> gatewayProvider;
    @Mock
    private RazorpayWebhookEventRepository webhookEventRepository;
    @Mock
    private OrderIntegrationClient orderClient;

    private PaymentService paymentService;
    private RazorpayService razorpayService;

    @BeforeEach
    void setUp() {
        when(gatewayProvider.getIfAvailable()).thenReturn(razorpayGateway);
        PaymentProvider sim = new SimulatedPaymentProvider();
        paymentService = new PaymentService(paymentRepository, new PaymentMapper(), sim, notificationProducer, gatewayProvider);

        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_refundunit1");
        props.setKeySecret("unit_secret");
        props.setWebhookSecret("unit_secret");
        props.setMode("TEST");
        razorpayService = new RazorpayService(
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

    private Payment sampleSucceededRazorpayPayment() {
        return Payment.builder()
                .id(457)
                .orderId(405)
                .orderReference("ORD-405")
                .customerId("cust-1")
                .amount(new BigDecimal("79.99"))
                .currency("INR")
                .paymentMethod(PaymentMethod.RAZORPAY)
                .status(PaymentStatus.SUCCEEDED)
                .providerName("RAZORPAY")
                .transactionId("pay_rzp_457")
                .razorpayOrderId("order_rzp_405")
                .razorpayPaymentId("pay_rzp_457")
                .createdDate(LocalDateTime.now())
                .build();
    }

    @Test
    void refundCapturedPayment_processed_persistsRefundDetailsAndMarksRefunded() {
        Payment p = sampleSucceededRazorpayPayment();
        when(paymentRepository.findById(457)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchPayment("pay_rzp_457")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_457", "order_rzp_405", 7999L, "INR", "captured", true, 0L, null, null, null)
        );
        when(razorpayGateway.refundPayment("pay_rzp_457", 7999L, "DF-REF-457", "Cancelled by customer"))
                .thenReturn(new RazorpayRefundResult("rfnd_457", "pay_rzp_457", 7999L, "INR", "processed", "DF-REF-457", null));

        PaymentResponse res = paymentService.refundPayment(457, "Cancelled by customer", "cust-1", "CUSTOMER");

        assertThat(res.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(res.refundId()).isEqualTo("rfnd_457");
        assertThat(res.refundAmount()).isEqualByComparingTo("79.99");
        assertThat(res.refundStatus()).isEqualTo("PROCESSED");
        assertThat(res.refundedAt()).isNotNull();
        assertThat(res.refundError()).isNull();
        verify(notificationProducer).sendNotification(any());
    }

    @Test
    void refundPendingPayment_staysPendingUntilSyncConfirmsProcessed() {
        Payment p = sampleSucceededRazorpayPayment();
        when(paymentRepository.findById(457)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchPayment("pay_rzp_457")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_457", "order_rzp_405", 7999L, "INR", "captured", true, 0L, null, null, null)
        );
        when(razorpayGateway.refundPayment("pay_rzp_457", 7999L, "DF-REF-457", "Cancelled by customer"))
                .thenReturn(new RazorpayRefundResult("rfnd_pend_1", "pay_rzp_457", 7999L, "INR", "pending", "DF-REF-457", null));

        PaymentResponse pending = paymentService.refundPayment(457, "Cancelled by customer", "cust-1", "CUSTOMER");
        assertThat(pending.status()).isEqualTo(PaymentStatus.REFUND_PENDING);
        assertThat(pending.refundStatus()).isEqualTo("PENDING");
        assertThat(pending.refundId()).isEqualTo("rfnd_pend_1");
        assertThat(pending.refundedAt()).isNull();

        when(razorpayGateway.fetchRefund("pay_rzp_457", "rfnd_pend_1"))
                .thenReturn(new RazorpayRefundResult("rfnd_pend_1", "pay_rzp_457", 7999L, "INR", "processed", "DF-REF-457", null));

        PaymentResponse confirmed = paymentService.refundPayment(457, "Sync", "cust-1", "CUSTOMER");
        assertThat(confirmed.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(confirmed.refundedAt()).isNotNull();
        verify(razorpayGateway, never()).refundPayment(eq("pay_rzp_457"), eq(7999L), eq("DF-REF-457"), eq("Sync"));
    }

    @Test
    void refundAlreadyRefundedOnRazorpay_syncsWithoutCreatingDuplicateRefund() {
        Payment p = sampleSucceededRazorpayPayment();
        when(paymentRepository.findById(457)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchPayment("pay_rzp_457")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_457", "order_rzp_405", 7999L, "INR", "refunded", true, 7999L, "full", null, null)
        );
        when(razorpayGateway.fetchRefundsForPayment("pay_rzp_457")).thenReturn(
                List.of(new RazorpayRefundResult("rfnd_existing", "pay_rzp_457", 7999L, "INR", "processed", null, null))
        );

        PaymentResponse res = paymentService.refundPayment(457, "Retry cancel", "cust-1", "CUSTOMER");

        assertThat(res.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(res.refundId()).isEqualTo("rfnd_existing");
        verify(razorpayGateway, never()).refundPayment(anyString(), anyLong(), anyString(), anyString());
    }

    @Test
    void refundAuthorizedOrFailedPayment_persistsRefundFailedAndSkipsRefundApi() {
        Payment p = sampleSucceededRazorpayPayment();
        when(paymentRepository.findById(457)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchPayment("pay_rzp_457")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_457", "order_rzp_405", 7999L, "INR", "authorized", false, 0L, null, null, null)
        );

        assertThatThrownBy(() -> paymentService.refundPayment(457, "Cancel", "cust-1", "CUSTOMER"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getMsg()).contains("authorized"));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
        assertThat(p.getRefundStatus()).isEqualTo("FAILED");
        assertThat(p.getRefundError()).contains("not yet captured");
        verify(razorpayGateway, never()).refundPayment(anyString(), anyLong(), anyString(), anyString());

        p.setStatus(PaymentStatus.SUCCEEDED);
        when(razorpayGateway.fetchPayment("pay_rzp_457")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_457", "order_rzp_405", 7999L, "INR", "failed", false, 0L, null, "BAD_REQUEST", "Issuer declined")
        );
        assertThatThrownBy(() -> paymentService.refundPayment(457, "Cancel", "cust-1", "CUSTOMER"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getMsg()).contains("failed"));
    }

    @Test
    void duplicateLocalRefundAndUnauthorizedUser_areHandledSafely() {
        Payment p = sampleSucceededRazorpayPayment();
        p.setStatus(PaymentStatus.REFUNDED);
        p.setRefundId("rfnd_done");
        when(paymentRepository.findById(457)).thenReturn(Optional.of(p));

        PaymentResponse replay = paymentService.refundPayment(457, "Repeat", "cust-1", "CUSTOMER");
        assertThat(replay.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(replay.refundId()).isEqualTo("rfnd_done");
        verify(razorpayGateway, never()).fetchPayment(anyString());

        assertThatThrownBy(() -> paymentService.refundPayment(457, "Steal", "other-user", "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> paymentService.refundPayment(457, "Anon", "", "CUSTOMER"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void gatewayRefundFailure_persistsNonNullErrorMessageForRetry() {
        Payment p = sampleSucceededRazorpayPayment();
        when(paymentRepository.findById(457)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchPayment("pay_rzp_457")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_457", "order_rzp_405", 7999L, "INR", "captured", true, 0L, null, null, null)
        );
        when(razorpayGateway.refundPayment("pay_rzp_457", 7999L, "DF-REF-457", "Cancel"))
                .thenThrow(new BusinessException("Razorpay refund failed: BAD_REQUEST_ERROR:invalid request sent"));

        assertThatThrownBy(() -> paymentService.refundPayment(457, "Cancel", "cust-1", "CUSTOMER"))
                .isInstanceOf(BusinessException.class);

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
        assertThat(p.getRefundError()).contains("BAD_REQUEST_ERROR:invalid request sent");
        assertThat(p.getRefundedAt()).isNull();
    }

    @Test
    void refundProcessedWebhook_updatesPaymentAndNotifiesOrderService() {
        Payment p = sampleSucceededRazorpayPayment();
        p.setStatus(PaymentStatus.REFUND_PENDING);
        String payload = """
                {"event":"refund.processed","created_at":1700000009,"payload":{"refund":{"entity":{"id":"rfnd_wh_9","payment_id":"pay_rzp_457","amount":7999,"currency":"INR","status":"processed"}}}}
                """.trim();
        when(razorpayGateway.verifyWebhookSignature(payload, "valid-sig")).thenReturn(true);
        when(webhookEventRepository.existsById("evt-rfnd-1")).thenReturn(false);
        when(paymentRepository.findByRazorpayPaymentId("pay_rzp_457")).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(webhookEventRepository.saveAndFlush(any(RazorpayWebhookEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        var ack = razorpayService.processWebhook(payload, "valid-sig", "evt-rfnd-1");

        assertThat(ack.status()).isEqualTo("processed");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(p.getRefundId()).isEqualTo("rfnd_wh_9");
        verify(orderClient).notifyPaymentResult(eq(405), eq("REFUNDED"), eq(457), eq("rfnd_wh_9"));
    }

    @Test
    void refundFailedWithVanishedPhantomRefundId_clearsStaleIdWhenGatewayHasNoActiveRefunds() {
        Payment p = sampleSucceededRazorpayPayment();
        p.setId(458);
        p.setOrderId(406);
        p.setStatus(PaymentStatus.REFUND_FAILED);
        p.setRefundStatus("FAILED");
        p.setRefundId("rfnd_phantom_406");
        p.setRefundAmount(new BigDecimal("99.99"));
        p.setAmount(new BigDecimal("99.99"));
        p.setRazorpayPaymentId("pay_rzp_458");

        when(paymentRepository.findById(458)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchPayment("pay_rzp_458")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_458", "order_rzp_406", 9999L, "INR", "captured", true, 0L, null, null, null)
        );
        when(razorpayGateway.fetchRefundsForPayment("pay_rzp_458")).thenReturn(List.of());
        when(razorpayGateway.refundPayment("pay_rzp_458", 9999L, "DF-REF-458", "Retry cancel"))
                .thenThrow(new BusinessException("Razorpay refund failed: BAD_REQUEST_ERROR:invalid request sent"));

        assertThatThrownBy(() -> paymentService.refundPayment(458, "Retry cancel", "cust-1", "CUSTOMER"))
                .isInstanceOf(BusinessException.class);

        assertThat(p.getRefundId()).isNull();
        assertThat(p.getRefundAmount()).isNull();
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
        assertThat(p.getRefundStatus()).isEqualTo("FAILED");
        assertThat(p.getRefundError()).contains("BAD_REQUEST_ERROR:invalid request sent");
    }

    @Test
    void refundFailedWithActiveRefundOnRazorpay_reconcilesWithoutCreatingDuplicate() {
        Payment p = sampleSucceededRazorpayPayment();
        p.setId(458);
        p.setOrderId(406);
        p.setStatus(PaymentStatus.REFUND_FAILED);
        p.setRefundStatus("FAILED");
        p.setRefundId("rfnd_old_stale");
        p.setAmount(new BigDecimal("99.99"));
        p.setRazorpayPaymentId("pay_rzp_458");

        when(paymentRepository.findById(458)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchPayment("pay_rzp_458")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_458", "order_rzp_406", 9999L, "INR", "captured", true, 0L, null, null, null)
        );
        when(razorpayGateway.fetchRefundsForPayment("pay_rzp_458")).thenReturn(
                List.of(new RazorpayRefundResult("rfnd_real_406", "pay_rzp_458", 9999L, "INR", "processed", "DF-REF-458", null))
        );

        PaymentResponse res = paymentService.refundPayment(458, "Reconcile", "cust-1", "CUSTOMER");

        assertThat(res.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(res.refundId()).isEqualTo("rfnd_real_406");
        verify(razorpayGateway, never()).refundPayment(anyString(), anyLong(), anyString(), anyString());
    }

    @Test
    void refundPendingWithVanishedRefundId_clearsStaleIdAndMarksFailed() {
        Payment p = sampleSucceededRazorpayPayment();
        p.setStatus(PaymentStatus.REFUND_PENDING);
        p.setRefundStatus("PENDING");
        p.setRefundId("rfnd_vanished");
        p.setRefundAmount(new BigDecimal("79.99"));

        when(paymentRepository.findById(457)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchRefund("pay_rzp_457", "rfnd_vanished"))
                .thenThrow(new BusinessException("Unable to verify Razorpay refund status: input_validation_failed"));
        when(razorpayGateway.fetchPayment("pay_rzp_457")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_457", "order_rzp_405", 7999L, "INR", "captured", true, 0L, null, null, null)
        );
        when(razorpayGateway.fetchRefundsForPayment("pay_rzp_457")).thenReturn(List.of());

        assertThatThrownBy(() -> paymentService.refundPayment(457, "Sync", "cust-1", "CUSTOMER"))
                .isInstanceOf(BusinessException.class);

        assertThat(p.getRefundId()).isNull();
        assertThat(p.getRefundAmount()).isNull();
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUND_FAILED);
    }

    @Test
    void refundPendingWhenGatewayAlreadyRefunded_reconcilesToRefundedWithoutDuplicate() {
        Payment p = sampleSucceededRazorpayPayment();
        p.setStatus(PaymentStatus.REFUND_PENDING);
        p.setRefundStatus("PENDING");
        p.setRefundId("rfnd_old_id");

        when(paymentRepository.findById(457)).thenReturn(Optional.of(p));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(razorpayGateway.fetchRefund("pay_rzp_457", "rfnd_old_id"))
                .thenThrow(new BusinessException("input_validation_failed"));
        when(razorpayGateway.fetchPayment("pay_rzp_457")).thenReturn(
                new RazorpayPaymentDetails("pay_rzp_457", "order_rzp_405", 7999L, "INR", "refunded", true, 7999L, "full", null, null)
        );
        when(razorpayGateway.fetchRefundsForPayment("pay_rzp_457")).thenReturn(
                List.of(new RazorpayRefundResult("rfnd_final_405", "pay_rzp_457", 7999L, "INR", "processed", "DF-REF-457", null))
        );

        PaymentResponse res = paymentService.refundPayment(457, "Sync", "cust-1", "CUSTOMER");

        assertThat(res.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(res.refundId()).isEqualTo("rfnd_final_405");
        verify(razorpayGateway, never()).refundPayment(anyString(), anyLong(), anyString(), anyString());
    }
}
