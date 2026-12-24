package in.pandac.ecommerce.auth;

import java.time.Instant;

public record AuthEmailEvent(
        String eventId,
        String eventType,
        String customerId,
        String email,
        String customerName,
        String actionUrl,
        int expiresMinutes,
        Instant createdAt
) {}
