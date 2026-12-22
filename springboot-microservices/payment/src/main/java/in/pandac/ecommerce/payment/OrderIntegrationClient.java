package in.pandac.ecommerce.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import in.pandac.ecommerce.configuration.InternalServiceAuthFilter;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Map;

@Component
@Slf4j
public class OrderIntegrationClient {

    private final RestClient restClient;
    private final String orderServiceUrl;
    private final String internalToken;

    public OrderIntegrationClient(String orderServiceUrl) {
        this(orderServiceUrl, "");
    }

    @Autowired
    public OrderIntegrationClient(
            @Value("${application.config.order-url:http://localhost:8070/api/v1/orders}") String orderServiceUrl,
            @Value("${app.security.internal-token:}") String internalToken
    ) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(3000);
        rf.setReadTimeout(6000);
        this.restClient = RestClient.builder().requestFactory(rf).build();
        this.orderServiceUrl = orderServiceUrl != null ? orderServiceUrl.replaceAll("/+$", "") : "http://localhost:8070/api/v1/orders";
        this.internalToken = internalToken != null ? internalToken.trim() : "";
    }

    public OrderSummary fetchOrder(Integer orderId, String userId, String userRole) {
        try {
            return restClient.get()
                    .uri(orderServiceUrl + "/{id}", orderId)
                    .headers(h -> {
                        h.set("X-User-Id", userId != null ? userId : "");
                        h.set("X-User-Role", userRole != null ? userRole : "CUSTOMER");
                        if (!internalToken.isEmpty()) h.set(InternalServiceAuthFilter.HEADER, internalToken);
                    })
                    .retrieve()
                    .body(OrderSummary.class);
        } catch (HttpClientErrorException ex) {
            throw translateHttpError(ex, orderId);
        } catch (Exception ex) {
            log.warn("Failed fetching orderId={} from order-service: {}", orderId, ex.getMessage());
            throw new BusinessException("Unable to verify order details with Order Service.");
        }
    }

    public OrderSummary prepareOrderForPayment(Integer orderId, String userId, String userRole) {
        try {
            return restClient.post()
                    .uri(orderServiceUrl + "/{id}/prepare-payment", orderId)
                    .headers(h -> {
                        h.set("X-User-Id", userId != null ? userId : "");
                        h.set("X-User-Role", userRole != null ? userRole : "CUSTOMER");
                        if (!internalToken.isEmpty()) h.set(InternalServiceAuthFilter.HEADER, internalToken);
                    })
                    .retrieve()
                    .body(OrderSummary.class);
        } catch (HttpClientErrorException ex) {
            throw translateHttpError(ex, orderId);
        } catch (Exception ex) {
            log.warn("Failed preparing payment retry for orderId={}: {}", orderId, ex.getMessage());
            throw new BusinessException("Unable to prepare order for payment retry.");
        }
    }

    public void notifyPaymentResult(Integer orderId, String status, Integer paymentId, String reason) {
        try {
            restClient.post()
                    .uri(orderServiceUrl + "/{id}/payment-result", orderId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> {
                        if (!internalToken.isEmpty()) h.set(InternalServiceAuthFilter.HEADER, internalToken);
                    })
                    .body(Map.of(
                            "status", status,
                            "paymentId", paymentId != null ? paymentId : 0,
                            "reason", reason != null ? reason : ""
                    ))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException ex) {
            throw translateHttpError(ex, orderId);
        } catch (Exception ex) {
            log.warn("Failed syncing payment result to orderId={} status={} err={}", orderId, status, ex.getMessage());
            throw new BusinessException("Payment was processed, but Order Service update failed: " + ex.getMessage());
        }
    }

    private RuntimeException translateHttpError(HttpClientErrorException ex, Integer orderId) {
        if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED) {
            return new UnauthorizedException("Authentication required to access order #" + orderId + ".");
        }
        if (ex.getStatusCode() == HttpStatus.FORBIDDEN) {
            return new ForbiddenException("You do not have permission to pay for order #" + orderId + ".");
        }
        if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
            return new EntityNotFoundException("No order found with ID: " + orderId);
        }
        String msg = ex.getResponseBodyAsString();
        return new BusinessException(msg != null && !msg.isBlank() ? extractMessage(msg) : "Order service rejected payment update.");
    }

    private String extractMessage(String raw) {
        if (raw.contains("\"message\"")) {
            int idx = raw.indexOf("\"message\":\"");
            if (idx >= 0) {
                int start = idx + 11;
                int end = raw.indexOf('"', start);
                if (end > start) {
                    return raw.substring(start, end);
                }
            }
        }
        return raw;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OrderSummary(
            Integer id,
            String reference,
            BigDecimal totalAmount,
            String paymentMethod,
            String status,
            String customerId,
            Integer paymentId
    ) {}
}
