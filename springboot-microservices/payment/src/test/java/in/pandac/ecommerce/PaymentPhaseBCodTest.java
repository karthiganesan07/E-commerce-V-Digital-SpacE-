package in.pandac.ecommerce;

import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import in.pandac.ecommerce.notification.NotificationProducer;
import in.pandac.ecommerce.payment.Customer;
import in.pandac.ecommerce.payment.OrderIntegrationClient;
import in.pandac.ecommerce.payment.OrderIntegrationClient.OrderSummary;
import in.pandac.ecommerce.payment.Payment;
import in.pandac.ecommerce.payment.PaymentController;
import in.pandac.ecommerce.payment.PaymentMapper;
import in.pandac.ecommerce.payment.PaymentMethod;
import in.pandac.ecommerce.payment.PaymentRepository;
import in.pandac.ecommerce.payment.PaymentRequest;
import in.pandac.ecommerce.payment.PaymentResponse;
import in.pandac.ecommerce.payment.PaymentService;
import in.pandac.ecommerce.payment.PaymentStatus;
import in.pandac.ecommerce.payment.RazorpayDtos.CreateRazorpayOrderRequest;
import in.pandac.ecommerce.payment.RazorpayGateway;
import in.pandac.ecommerce.payment.RazorpayService;
import in.pandac.ecommerce.payment.RazorpayWebhookEventRepository;
import in.pandac.ecommerce.payment.SimulatedPaymentProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PaymentPhaseBCodTest {

    @Mock private PaymentRepository repository;
    @Mock private NotificationProducer notificationProducer;
    @Mock private RazorpayWebhookEventRepository webhookRepo;
    @Mock private RazorpayGateway razorpayGateway;
    @Mock private OrderIntegrationClient orderClient;

    private PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(repository, new PaymentMapper(), new SimulatedPaymentProvider(), notificationProducer);
    }

    @Test
    void codPayment_createsDueOnDelivery_andAdminCollectionIsIdempotent() {
        when(repository.findByIdempotencyKey("cod-idem-1")).thenReturn(Optional.empty());
        when(repository.existsByOrderIdAndStatusIn(900, PaymentService.SETTLED_STATUSES)).thenReturn(false);
        when(repository.findTopByOrderIdAndStatusOrderByIdDesc(900, PaymentStatus.PAYMENT_DUE_ON_DELIVERY))
                .thenReturn(Optional.empty());
        when(repository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(901);
            return p;
        });

        PaymentResponse created = service.createPayment(new PaymentRequest(
                null, new BigDecimal("1499.00"), PaymentMethod.COD, 900, "ORD-900",
                new Customer("cust-1", "Asha", "Rao", "asha@gmail.com"), null, false
        ), "cod-idem-1");

        assertThat(created.status()).isEqualTo(PaymentStatus.PAYMENT_DUE_ON_DELIVERY);
        assertThat(created.transactionId()).startsWith("COD-");
        assertThat(created.providerName()).isEqualTo("CASH_ON_DELIVERY");
        // No premature SUCCEEDED payment notification on COD order creation
        verify(notificationProducer, never()).sendNotification(any());

        // Non-admin blocked from recording COD cash collection
        assertThatThrownBy(() -> service.collectCodPayment(900, "cust-1", "CUSTOMER", "CASH-1"))
                .isInstanceOf(ForbiddenException.class);

        // Refund cannot run while COD payment is uncollected
        Payment due = Payment.builder()
                .id(901).orderId(900).orderReference("ORD-900").customerId("cust-1")
                .amount(new BigDecimal("1499.00")).paymentMethod(PaymentMethod.COD)
                .status(PaymentStatus.PAYMENT_DUE_ON_DELIVERY).providerName("CASH_ON_DELIVERY")
                .transactionId("COD-900").build();
        assertThatThrownBy(() -> {
            when(repository.findById(901)).thenReturn(Optional.of(due));
            service.refundPayment(901, "Premature refund", "admin-1", "ADMIN");
        }).isInstanceOf(BusinessException.class);

        // Admin records cash collection
        when(repository.findAllByOrderIdOrderByCreatedDateDesc(900)).thenReturn(List.of(due));
        PaymentResponse collected = service.collectCodPayment(900, "admin-1", "ADMIN", "COD-RCPT-900");
        assertThat(collected.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(collected.collectionReference()).isEqualTo("COD-RCPT-900");
        verify(notificationProducer, times(1)).sendNotification(any());

        // Repeating collection is idempotent and does not double-notify
        PaymentResponse replay = service.collectCodPayment(900, "admin-1", "ADMIN", "COD-RCPT-900");
        assertThat(replay.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(notificationProducer, times(1)).sendNotification(any());
    }

    @Test
    void codCancellationPriorToCollection_closesWithoutRefund_andRazorpayBlocksCodOrders() throws Exception {
        Payment due = Payment.builder()
                .id(902).orderId(902).customerId("cust-1")
                .amount(new BigDecimal("999.00")).paymentMethod(PaymentMethod.COD)
                .status(PaymentStatus.PAYMENT_DUE_ON_DELIVERY).providerName("CASH_ON_DELIVERY")
                .build();
        when(repository.findAllByOrderIdOrderByCreatedDateDesc(902)).thenReturn(List.of(due));
        when(repository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse cancelled = service.cancelUncollectedCodPayment(902, "Customer cancelled", "cust-1", "CUSTOMER");
        assertThat(cancelled.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(cancelled.refundId()).isNull();

        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_dummy");
        props.setKeySecret("secret_dummy");
        RazorpayService rzp = new RazorpayService(
                repository, webhookRepo, new PaymentMapper(), props, razorpayGateway,
                orderClient, notificationProducer, new ObjectMapper()
        );
        when(orderClient.fetchOrder(905, "cust-1", "CUSTOMER")).thenReturn(new OrderSummary(
                905, "ORD-905", new BigDecimal("799.00"), "COD", "CONFIRMED", "cust-1", null
        ));
        assertThatThrownBy(() -> rzp.createRazorpayOrder(
                new CreateRazorpayOrderRequest(905, null), null, "cust-1", "CUSTOMER"
        )).isInstanceOf(BusinessException.class);

        MockMvc mvc = MockMvcBuilders.standaloneSetup(new PaymentController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        mvc.perform(post("/api/v1/payments/order/900/cod-collect")
                        .header("X-User-Role", "CUSTOMER")
                        .header("X-User-Id", "cust-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }
}
