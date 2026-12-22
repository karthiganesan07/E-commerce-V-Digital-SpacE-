package in.pandac.ecommerce;

import in.pandac.ecommerce.email.EmailService;
import in.pandac.ecommerce.kafka.NotificationsConsumer;
import in.pandac.ecommerce.kafka.order.Customer;
import in.pandac.ecommerce.kafka.order.OrderConfirmation;
import in.pandac.ecommerce.kafka.order.OrderStatusEvent;
import in.pandac.ecommerce.kafka.payment.PaymentConfirmation;
import in.pandac.ecommerce.kafka.payment.PaymentMethod;
import in.pandac.ecommerce.notification.Notification;
import in.pandac.ecommerce.notification.NotificationRepository;
import in.pandac.ecommerce.notification.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotificationsConsumerM5Test {

    @Mock
    private NotificationRepository repository;
    @Mock
    private EmailService emailService;

    private NotificationsConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new NotificationsConsumer(repository, emailService);
    }

    @Test
    void consumePaymentNotification_failed_savesCustomerAndAdminAlerts() {
        var event = new PaymentConfirmation(
                "ORD-FAIL-1",
                new BigDecimal("120.00"),
                PaymentMethod.VISA,
                "Ada",
                "Lovelace",
                "ada@example.com",
                77,
                "cust-1",
                "FAILED",
                "Declined by issuer",
                "TX-FAIL1"
        );

        consumer.consumePaymentNotification(event, "corr-1");

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository, times(2)).save(captor.capture());
        List<Notification> saved = captor.getAllValues();
        assertThat(saved).extracting(Notification::getType).containsOnly(NotificationType.PAYMENT_FAILED);
        assertThat(saved).extracting(Notification::getRecipientRole).containsExactlyInAnyOrder("CUSTOMER", "ADMIN");
        verify(emailService).sendPaymentFailureEmail(
                eq("ada@example.com"), eq("Ada Lovelace"), any(), eq("ORD-FAIL-1"), eq("Declined by issuer"));
    }

    @Test
    void consumeOrderConfirmation_malformed_throwsForRetryAndDlt() {
        var bad = new OrderConfirmation(null, BigDecimal.TEN, PaymentMethod.PAYPAL, null, List.of(), null);

        assertThatThrownBy(() -> consumer.consumeOrderConfirmationNotifications(bad, "corr-bad"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void consumeOrderStatusUpdate_savesScopedNotification() {
        var event = new OrderStatusEvent(
                88, "ORD-88", "cust-1", "Ada", "Lovelace", "ada@example.com",
                "CONFIRMED", "SHIPPED", new BigDecimal("99.99"), "Dispatched via UPS", LocalDateTime.now()
        );

        consumer.consumeOrderStatusUpdate(event, "corr-st");

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(captor.capture());
        Notification n = captor.getValue();
        assertThat(n.getType()).isEqualTo(NotificationType.ORDER_STATUS_UPDATED);
        assertThat(n.getRecipientCustomerId()).isEqualTo("cust-1");
        assertThat(n.getMessage()).contains("SHIPPED");
    }

    @Test
    void consumeOrderConfirmation_valid_savesCustomerAndAdmin() {
        var event = new OrderConfirmation(
                "ORD-OK", new BigDecimal("99.99"), PaymentMethod.CREDIT_CARD,
                new Customer("cust-1", "Ada", "Lovelace", "ada@example.com"),
                List.of(), 91
        );

        consumer.consumeOrderConfirmationNotifications(event, "corr-ok");

        verify(repository, times(2)).save(any(Notification.class));
        verify(emailService).sendOrderSuccessEmail(eq("ada@example.com"), eq("Ada Lovelace"), any(), eq("ORD-OK"), any());
    }

    @Test
    void consumePaymentNotification_refundLifecycleStatuses_saveAccurateTitles() {
        var pending = new PaymentConfirmation(
                "ORD-REF-1", new BigDecimal("79.99"), PaymentMethod.RAZORPAY,
                "Ada", "Lovelace", "", 405, "cust-1",
                "REFUND_PENDING", "Refund initiated", "rfnd_1"
        );
        consumer.consumePaymentNotification(pending, "corr-rp");

        var processing = new PaymentConfirmation(
                "ORD-REF-2", new BigDecimal("79.99"), PaymentMethod.RAZORPAY,
                "Ada", "Lovelace", "", 406, "cust-1",
                "REFUND_PROCESSING", "Refund processing", "rfnd_2"
        );
        consumer.consumePaymentNotification(processing, "corr-rproc");

        var failed = new PaymentConfirmation(
                "ORD-REF-3", new BigDecimal("79.99"), PaymentMethod.RAZORPAY,
                "Ada", "Lovelace", "", 407, "cust-1",
                "REFUND_FAILED", "Gateway rejected", "rfnd_3"
        );
        consumer.consumePaymentNotification(failed, "corr-rf");

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        // 1 customer for pending + 1 customer for processing + 1 customer & 1 admin for failed
        verify(repository, times(4)).save(captor.capture());
        List<Notification> saved = captor.getAllValues();
        assertThat(saved.get(0).getTitle()).isEqualTo("Refund Pending");
        assertThat(saved.get(1).getTitle()).isEqualTo("Refund Processing");
        assertThat(saved.get(2).getTitle()).isEqualTo("Refund Failed");
        assertThat(saved.get(2).getType()).isEqualTo(NotificationType.PAYMENT_FAILED);
        assertThat(saved.get(3).getRecipientRole()).isEqualTo("ADMIN");
    }
}
