package in.pandac.ecommerce.kafka.order;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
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
