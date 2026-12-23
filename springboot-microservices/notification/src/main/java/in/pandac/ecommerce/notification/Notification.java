package in.pandac.ecommerce.notification;

import in.pandac.ecommerce.kafka.order.OrderConfirmation;
import in.pandac.ecommerce.kafka.payment.PaymentConfirmation;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Getter
@Setter
@Document(collection = "notification")
@CompoundIndex(name = "idx_notif_recipient_date", def = "{'recipientCustomerId': 1, 'notificationDate': -1}")
public class Notification {

    @Id
    private String id;

    private NotificationType type;

    private LocalDateTime notificationDate;

    @Indexed
    private String recipientCustomerId;

    @Indexed
    private String recipientRole;

    @Indexed(unique = true, sparse = true)
    private String dedupeKey;

    private String title;

    private String message;

    @Builder.Default
    private boolean read = false;

    private LocalDateTime readAt;

    private Integer orderId;

    private String orderReference;

    private OrderConfirmation orderConfirmation;

    private PaymentConfirmation paymentConfirmation;
}
