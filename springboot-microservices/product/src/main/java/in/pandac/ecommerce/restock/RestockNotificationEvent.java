package in.pandac.ecommerce.restock;

import java.math.BigDecimal;
import java.time.LocalDateTime;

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
