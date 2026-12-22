package in.pandac.ecommerce;

import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.notification.NotificationProducer;
import in.pandac.ecommerce.payment.Customer;
import in.pandac.ecommerce.payment.Payment;
import in.pandac.ecommerce.payment.PaymentMapper;
import in.pandac.ecommerce.payment.PaymentMethod;
import in.pandac.ecommerce.payment.PaymentRepository;
import in.pandac.ecommerce.payment.PaymentRequest;
import in.pandac.ecommerce.payment.PaymentResponse;
import in.pandac.ecommerce.payment.PaymentService;
import in.pandac.ecommerce.payment.PaymentStatus;
import in.pandac.ecommerce.payment.SimulatedPaymentProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceM4Test {

    @Mock
    private PaymentRepository repository;
    @Mock
    private NotificationProducer notificationProducer;

    private PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(repository, new PaymentMapper(), new SimulatedPaymentProvider(), notificationProducer);
    }

    @Test
    void createPayment_succeedsAndRecordsTransactionId() {
        when(repository.findByIdempotencyKey("idem-1")).thenReturn(Optional.empty());
        when(repository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(10);
            p.setCreatedDate(LocalDateTime.now());
            return p;
        });

        var req = new PaymentRequest(
                null,
                new BigDecimal("199.99"),
                PaymentMethod.CREDIT_CARD,
                42,
                "ORD-42",
                new Customer("cust-1", "Ada", "Lovelace", "ada@example.com"),
                null,
                false
        );

        PaymentResponse res = service.createPayment(req, "idem-1");

        assertThat(res.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(res.transactionId()).startsWith("TX-");
        assertThat(res.providerName()).isEqualTo("SIMULATED");
        assertThat(res.customerId()).isEqualTo("cust-1");
        verify(notificationProducer).sendNotification(any());
    }

    @Test
    void createPayment_simulateFailure_recordsFailedStatus() {
        when(repository.findByIdempotencyKey("idem-fail")).thenReturn(Optional.empty());
        when(repository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(11);
            return p;
        });

        var req = new PaymentRequest(
                null,
                new BigDecimal("50.00"),
                PaymentMethod.VISA,
                43,
                "ORD-43",
                new Customer("cust-1", "Ada", "Lovelace", "ada@example.com"),
                "idem-fail",
                true
        );

        PaymentResponse res = service.createPayment(req, null);

        assertThat(res.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(res.failureReason()).contains("decline");
    }

    @Test
    void createPayment_duplicateIdempotencyKey_returnsExistingWithoutDuplicateSave() {
        Payment existing = Payment.builder()
                .id(77)
                .transactionId("TX-EXISTING77")
                .idempotencyKey("dup-key")
                .orderId(50)
                .customerId("cust-1")
                .amount(new BigDecimal("120.00"))
                .paymentMethod(PaymentMethod.PAYPAL)
                .status(PaymentStatus.SUCCEEDED)
                .providerName("SIMULATED")
                .build();
        when(repository.findByIdempotencyKey("dup-key")).thenReturn(Optional.of(existing));

        var req = new PaymentRequest(
                null,
                new BigDecimal("120.00"),
                PaymentMethod.PAYPAL,
                50,
                "ORD-50",
                new Customer("cust-1", "Ada", "Lovelace", "ada@example.com"),
                null,
                false
        );

        PaymentResponse res = service.createPayment(req, "dup-key");

        assertThat(res.id()).isEqualTo(77);
        assertThat(res.transactionId()).isEqualTo("TX-EXISTING77");
        verify(repository, never()).save(any());
        verify(notificationProducer, never()).sendNotification(any());
    }

    @Test
    void refundPayment_succeededPayment_transitionsToRefunded() {
        Payment existing = Payment.builder()
                .id(88)
                .transactionId("TX-88")
                .orderId(88)
                .customerId("cust-1")
                .amount(new BigDecimal("85.00"))
                .paymentMethod(PaymentMethod.CREDIT_CARD)
                .status(PaymentStatus.SUCCEEDED)
                .providerName("SIMULATED")
                .build();
        when(repository.findById(88)).thenReturn(Optional.of(existing));
        when(repository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse res = service.refundPayment(88, "Customer requested cancellation");

        assertThat(res.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(res.refundedAt()).isNotNull();
    }

    @Test
    void refundPayment_failedPayment_throwsBusinessException() {
        Payment failed = Payment.builder()
                .id(89)
                .transactionId("TX-89")
                .status(PaymentStatus.FAILED)
                .providerName("SIMULATED")
                .build();
        when(repository.findById(89)).thenReturn(Optional.of(failed));

        assertThatThrownBy(() -> service.refundPayment(89, "test"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void findById_differentCustomer_throwsForbidden() {
        Payment payment = Payment.builder()
                .id(90)
                .transactionId("TX-90")
                .customerId("owner-1")
                .status(PaymentStatus.SUCCEEDED)
                .providerName("SIMULATED")
                .build();
        when(repository.findById(90)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> service.findById(90, "other-user", "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
    }
}
