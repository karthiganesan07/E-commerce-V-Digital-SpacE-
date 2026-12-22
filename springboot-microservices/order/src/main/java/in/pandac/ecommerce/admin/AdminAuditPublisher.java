package in.pandac.ecommerce.admin;

import in.pandac.ecommerce.config.InternalServiceAuthFilter;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Component
@Slf4j
public class AdminAuditPublisher {

    private final RestClient restClient;
    private final String internalToken;

    public AdminAuditPublisher(String customerUrl) {
        this(customerUrl, "");
    }

    @Autowired
    public AdminAuditPublisher(
            @Value("${application.config.customer-url:http://localhost:8090/api/v1/customers}") String customerUrl,
            @Value("${app.security.internal-token:}") String internalToken
    ) {
        String auditUrl = customerUrl.replaceAll("/customers/?$", "/admin/audit-logs");
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = RestClient.builder().baseUrl(auditUrl).requestFactory(factory).build();
        this.internalToken = internalToken != null ? internalToken.trim() : "";
    }

    public void publish(
            String actorId,
            String actorEmail,
            String action,
            String entityType,
            String entityId,
            String beforeSummary,
            String afterSummary
    ) {
        try {
            var payload = new AuditPayload(
                    actorId, actorEmail, action, entityType, entityId,
                    beforeSummary, afterSummary, MDC.get("correlationId")
            );
            restClient.post()
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> {
                        if (actorId != null) h.set("X-User-Id", actorId);
                        if (actorEmail != null) h.set("X-User-Email", actorEmail);
                        h.set("X-User-Role", "ADMIN");
                        if (!internalToken.isEmpty()) {
                            h.set(InternalServiceAuthFilter.HEADER, internalToken);
                        }
                    })
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.debug("Audit publish skipped action={} err={}", action, ex.getMessage());
        }
    }

    private record AuditPayload(
            String actorId,
            String actorEmail,
            String action,
            String entityType,
            String entityId,
            String beforeSummary,
            String afterSummary,
            String correlationId
    ) {}
}
