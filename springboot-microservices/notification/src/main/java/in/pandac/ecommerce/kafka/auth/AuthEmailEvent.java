package in.pandac.ecommerce.kafka.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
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
