package in.pandac.ecommerce.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import in.pandac.ecommerce.config.InternalServiceAuthFilter;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
public class OrderAiClient {

    private final RestClient restClient;
    private final String internalToken;

    public OrderAiClient(String orderBaseUrl) {
        this(orderBaseUrl, "");
    }

    @Autowired
    public OrderAiClient(
            @Value("${app.services.order-url:http://localhost:8070/api/v1/orders}") String orderBaseUrl,
            @Value("${app.security.internal-token:}") String internalToken
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(4));
        this.restClient = RestClient.builder()
                .baseUrl(orderBaseUrl)
                .requestFactory(factory)
                .build();
        this.internalToken = internalToken != null ? internalToken.trim() : "";
    }

    public List<OrderSummaryDto> fetchMyOrders(String userId) {
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        try {
            List<OrderSummaryDto> res = restClient.get()
                    .uri("/me")
                    .headers(h -> {
                        h.set("X-User-Id", userId);
                        h.set("X-User-Role", "CUSTOMER");
                        if (!internalToken.isEmpty()) {
                            h.set(InternalServiceAuthFilter.HEADER, internalToken);
                        }
                        String cid = MDC.get("correlationId");
                        if (cid != null && !cid.isBlank()) {
                            h.set("X-Correlation-Id", cid);
                        }
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return res != null ? res : List.of();
        } catch (Exception ex) {
            log.warn("Unable to fetch customer orders for AI context err={}", ex.getMessage());
            return List.of();
        }
    }

    public List<OrderSummaryDto> fetchAllOrdersAsAdmin() {
        try {
            List<OrderSummaryDto> res = restClient.get()
                    .headers(h -> {
                        h.set("X-User-Role", "ADMIN");
                        if (!internalToken.isEmpty()) {
                            h.set(InternalServiceAuthFilter.HEADER, internalToken);
                        }
                        String cid = MDC.get("correlationId");
                        if (cid != null && !cid.isBlank()) {
                            h.set("X-Correlation-Id", cid);
                        }
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return res != null ? res : List.of();
        } catch (Exception ex) {
            log.warn("Unable to fetch admin orders for AI summary err={}", ex.getMessage());
            return List.of();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OrderSummaryDto(
            Integer id,
            String reference,
            BigDecimal totalAmount,
            String status,
            String customerId,
            LocalDateTime createdDate,
            List<OrderLineSummaryDto> orderLines
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OrderLineSummaryDto(
            Integer productId,
            String productName,
            double quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal
    ) {}
}
