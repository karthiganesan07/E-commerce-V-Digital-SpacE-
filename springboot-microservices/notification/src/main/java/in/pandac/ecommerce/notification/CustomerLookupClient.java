package in.pandac.ecommerce.notification;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import in.pandac.ecommerce.config.InternalServiceAuthFilter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;

/**
 * Lightweight internal customer lookup used when Kafka payment/refund events
 * omit the customer's email address (e.g., gateway webhook or direct refund events).
 * Fails softly so missing lookup availability never breaks refund processing.
 */
@Component
@Slf4j
public class CustomerLookupClient {

    private final RestClient restClient;
    private final String customerServiceUrl;
    private final String internalToken;

    @Autowired
    public CustomerLookupClient(
            @Value("${application.config.customer-url:http://localhost:8090/api/v1/customers}") String customerServiceUrl,
            @Value("${app.security.internal-token:}") String internalToken
    ) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(3000);
        rf.setReadTimeout(4000);
        this.restClient = RestClient.builder().requestFactory(rf).build();
        this.customerServiceUrl = customerServiceUrl != null
                ? customerServiceUrl.replaceAll("/+$", "")
                : "http://localhost:8090/api/v1/customers";
        this.internalToken = internalToken != null ? internalToken.trim() : "";
    }

    public Optional<CustomerProfile> findCustomerById(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            return Optional.empty();
        }
        try {
            CustomerProfile profile = restClient.get()
                    .uri(customerServiceUrl + "/{id}", customerId.trim())
                    .headers(h -> {
                        if (!internalToken.isEmpty()) {
                            h.set(InternalServiceAuthFilter.HEADER, internalToken);
                        }
                    })
                    .retrieve()
                    .body(CustomerProfile.class);
            return Optional.ofNullable(profile);
        } catch (Exception ex) {
            log.warn("Unable to resolve customer email for customerId={}: {}", customerId, ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CustomerProfile(
            String id,
            String firstname,
            String lastname,
            String email
    ) {}
}
