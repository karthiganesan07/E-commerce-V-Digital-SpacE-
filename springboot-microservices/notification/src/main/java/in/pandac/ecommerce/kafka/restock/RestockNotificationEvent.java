package in.pandac.ecommerce.kafka.restock;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RestockNotificationEvent(
        Long subscriptionId,
        String customerId,
        String customerEmail,
        Integer productId,
        String productSku,
        String productName,
        String imageUrl,
        double newQuantity,
        BigDecimal unitPrice,
        boolean notifyEmail,
        LocalDateTime restockedAt
) {}
