package in.pandac.ecommerce.restock;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class RestockDtos {

    private RestockDtos() {}

    public record SubscribeRestockRequest(
            Boolean notifyInApp,
            Boolean notifyEmail
    ) {}

    public record RestockSubscriptionResponse(
            Long id,
            Integer productId,
            String productSku,
            String productName,
            String imageUrl,
            BigDecimal effectivePrice,
            double availableQuantity,
            boolean active,
            String status,
            boolean notifyInApp,
            boolean notifyEmail,
            LocalDateTime createdAt,
            LocalDateTime notifiedAt
    ) {}
}
