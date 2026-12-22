package in.pandac.ecommerce;

import in.pandac.ecommerce.configuration.InternalServiceAuthFilter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class InternalServiceAuthFilterTest {

    @Test
    void missingOrWrongToken_returns401Json() throws Exception {
        InternalServiceAuthFilter filter = new InternalServiceAuthFilter("expected-secret-token");

        MockHttpServletRequest noHeader = new MockHttpServletRequest("GET", "/api/v1/payments");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        AtomicBoolean called1 = new AtomicBoolean(false);
        filter.doFilter(noHeader, res1, (req, resp) -> called1.set(true));
        assertThat(called1.get()).isFalse();
        assertThat(res1.getStatus()).isEqualTo(401);
        assertThat(res1.getContentAsString()).contains("Direct service access denied");

        MockHttpServletRequest badHeader = new MockHttpServletRequest("GET", "/api/v1/payments");
        badHeader.addHeader(InternalServiceAuthFilter.HEADER, "wrong-token");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        AtomicBoolean called2 = new AtomicBoolean(false);
        filter.doFilter(badHeader, res2, (req, resp) -> called2.set(true));
        assertThat(called2.get()).isFalse();
        assertThat(res2.getStatus()).isEqualTo(401);
    }

    @Test
    void validTokenAndHealthEndpoint_passThrough() throws Exception {
        InternalServiceAuthFilter filter = new InternalServiceAuthFilter("expected-secret-token");

        MockHttpServletRequest valid = new MockHttpServletRequest("GET", "/api/v1/payments");
        valid.addHeader(InternalServiceAuthFilter.HEADER, "expected-secret-token");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        AtomicBoolean called1 = new AtomicBoolean(false);
        filter.doFilter(valid, res1, (req, resp) -> called1.set(true));
        assertThat(called1.get()).isTrue();

        MockHttpServletRequest health = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        FilterChain chain2 = (req, resp) -> res2.setStatus(200);
        filter.doFilter(health, res2, chain2);
        assertThat(res2.getStatus()).isEqualTo(200);

        MockHttpServletRequest prom = new MockHttpServletRequest("GET", "/actuator/prometheus");
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        filter.doFilter(prom, res3, (req, resp) -> res3.setStatus(200));
        assertThat(res3.getStatus()).isEqualTo(401);
    }
}
