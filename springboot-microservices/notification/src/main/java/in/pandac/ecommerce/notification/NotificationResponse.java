package in.pandac.ecommerce.notification;

import java.time.LocalDateTime;

public record NotificationResponse(
        String id,
        NotificationType type,
        LocalDateTime notificationDate,
        String recipientCustomerId,
        String recipientRole,
        String title,
        String message,
        boolean read,
        LocalDateTime readAt,
        Integer orderId,
        String orderReference
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getType(),
                n.getNotificationDate(),
                n.getRecipientCustomerId(),
                n.getRecipientRole(),
                n.getTitle(),
                n.getMessage(),
                n.isRead(),
                n.getReadAt(),
                n.getOrderId(),
                n.getOrderReference()
        );
    }
}
