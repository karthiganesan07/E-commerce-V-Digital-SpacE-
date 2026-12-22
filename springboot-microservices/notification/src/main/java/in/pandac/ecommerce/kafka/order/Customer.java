package in.pandac.ecommerce.kafka.order;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Customer(
        String id,
        String firstname,
        String lastname,
        String email
) {
}
