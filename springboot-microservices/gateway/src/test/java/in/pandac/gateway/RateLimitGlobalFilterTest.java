package in.pandac.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.gateway.filter.GatewayErrorWriter;
import in.pandac.gateway.filter.RateLimitGlobalFilter;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitGlobalFilterTest {

    @Test
    void authRateLimitExceeded_returns429() {
        var filter = new RateLimitGlobalFilter(true, 2, 10, 10, new GatewayErrorWriter(new ObjectMapper()));

        var ex1 = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login"));
        var ex2 = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login"));
        var ex3 = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login"));

        filter.filter(ex1, e -> Mono.empty()).block();
        filter.filter(ex2, e -> Mono.empty()).block();
        filter.filter(ex3, e -> Mono.empty()).block();

        assertThat(ex1.getResponse().getStatusCode()).isNull();
        assertThat(ex2.getResponse().getStatusCode()).isNull();
        assertThat(ex3.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(ex3.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("60");
    }
}
