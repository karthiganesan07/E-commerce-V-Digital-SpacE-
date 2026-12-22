package in.pandac.ecommerce;

import in.pandac.ecommerce.exception.CustomerNotFoundException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerErrorHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void duplicateKey_returns409WithCorrelationId() {
        MDC.put("correlationId", "corr-123");
        var req = new MockHttpServletRequest("POST", "/api/v1/customers");
        var resp = handler.handleDuplicateKey(new DuplicateKeyException("dup"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().status()).isEqualTo(409);
        assertThat(resp.getBody().correlationId()).isEqualTo("corr-123");
        assertThat(resp.getBody().message()).contains("email");
    }

    @Test
    void notFound_returns404() {
        var req = new MockHttpServletRequest("GET", "/api/v1/customers/999");
        var resp = handler.handleNotFound(new CustomerNotFoundException("Not found"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().path()).isEqualTo("/api/v1/customers/999");
    }

    @Test
    void genericException_returnsSanitized500() {
        var req = new MockHttpServletRequest("GET", "/api/v1/customers");
        var resp = handler.handleGeneric(new RuntimeException("secret internal sql details"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().message()).doesNotContain("secret internal");
    }
}
