package in.pandac.ecommerce;

import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.NotificationNotFoundException;
import in.pandac.ecommerce.notification.Notification;
import in.pandac.ecommerce.notification.NotificationRepository;
import in.pandac.ecommerce.notification.NotificationResponse;
import in.pandac.ecommerce.notification.NotificationService;
import in.pandac.ecommerce.notification.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceM5Test {

    @Mock
    private NotificationRepository repository;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository);
    }

    @Test
    void findForUser_customer_returnsOnlyOwnScopedNotifications() {
        Notification n1 = Notification.builder()
                .id("n1")
                .type(NotificationType.ORDER_CONFIRMATION)
                .notificationDate(LocalDateTime.now())
                .recipientCustomerId("cust-1")
                .recipientRole("CUSTOMER")
                .title("Order Confirmed")
                .message("Order ORD-1 confirmed")
                .read(false)
                .orderReference("ORD-1")
                .build();
        when(repository.findByRecipientCustomerIdOrderByNotificationDateDesc("cust-1"))
                .thenReturn(List.of(n1));

        List<NotificationResponse> res = service.findForUser("cust-1", "CUSTOMER", false);

        assertThat(res).hasSize(1);
        assertThat(res.get(0).recipientCustomerId()).isEqualTo("cust-1");
        assertThat(res.get(0).read()).isFalse();
    }

    @Test
    void markRead_otherCustomer_throwsForbidden() {
        Notification other = Notification.builder()
                .id("n2")
                .recipientCustomerId("owner-1")
                .recipientRole("CUSTOMER")
                .read(false)
                .build();
        when(repository.findById("n2")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.markRead("n2", "attacker-2", "CUSTOMER"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void markRead_owner_setsReadTrueAndTimestamp() {
        Notification own = Notification.builder()
                .id("n3")
                .type(NotificationType.PAYMENT_FAILED)
                .recipientCustomerId("cust-1")
                .recipientRole("CUSTOMER")
                .title("Payment Declined")
                .read(false)
                .build();
        when(repository.findById("n3")).thenReturn(Optional.of(own));
        when(repository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationResponse res = service.markRead("n3", "cust-1", "CUSTOMER");

        assertThat(res.read()).isTrue();
        assertThat(res.readAt()).isNotNull();
    }

    @Test
    void markRead_missingId_throws404Exception() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead("missing", "cust-1", "CUSTOMER"))
                .isInstanceOf(NotificationNotFoundException.class);
    }

    @Test
    void markAllRead_admin_marksAllVisibleRead() {
        Notification sysAlert = Notification.builder()
                .id("a1").recipientRole("ADMIN").read(false).build();
        when(repository.findAdminVisibleUnread(any(), any())).thenReturn(List.of(sysAlert));

        int updated = service.markAllRead("admin-1", "ADMIN");

        assertThat(updated).isEqualTo(1);
        assertThat(sysAlert.isRead()).isTrue();
        verify(repository).saveAll(any());
    }
}
