package in.pandac.ecommerce;

import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;

class ProductErrorHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void entityNotFound_returns404NotFound() {
        MDC.put("correlationId", "prod-corr-1");
        var req = new MockHttpServletRequest("GET", "/api/v1/products/9999");
        var resp = handler.handleNotFound(new EntityNotFoundException("Product not found with ID:: 9999"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().status()).isEqualTo(404);
        assertThat(resp.getBody().error()).isEqualTo("Not Found");
        assertThat(resp.getBody().correlationId()).isEqualTo("prod-corr-1");
        assertThat(resp.getBody().path()).isEqualTo("/api/v1/products/9999");
    }

    @Test
    void dataIntegrityViolation_returns409() {
        var req = new MockHttpServletRequest("POST", "/api/v1/products");
        var resp = handler.handleConflict(new DataIntegrityViolationException("constraint"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void noResourceFound_returns404NotFound() {
        var req = new MockHttpServletRequest("GET", "/unknown/static/path");
        var resp = handler.handleNoResource(new NoResourceFoundException(HttpMethod.GET, "/unknown/static/path"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().status()).isEqualTo(404);
    }

    @Test
    void genericException_returnsSanitized500() {
        var req = new MockHttpServletRequest("GET", "/api/v1/products");
        var resp = handler.handleGeneric(new IllegalStateException("internal stack"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().message()).doesNotContain("internal stack");
    }
}
