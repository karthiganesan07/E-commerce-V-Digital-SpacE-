package in.pandac.ecommerce.kafka;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderStatusEvent(
        Integer orderId,
        String orderReference,
        String customerId,
        String customerFirstname,
        String customerLastname,
        String customerEmail,
        String previousStatus,
        String newStatus,
        BigDecimal totalAmount,
        String reason,
        LocalDateTime changedAt
) {
}
