package in.pandac.ecommerce;

import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentErrorHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void businessException_returns400WithCorrelationId() {
        MDC.put("correlationId", "pay-corr-1");
        var req = new MockHttpServletRequest("POST", "/api/v1/payments");
        var resp = handler.handleBusiness(new BusinessException("Bad payment"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().correlationId()).isEqualTo("pay-corr-1");
    }

    @Test
    void conflict_returns409() {
        var req = new MockHttpServletRequest("POST", "/api/v1/payments");
        var resp = handler.handleConflict(new DataIntegrityViolationException("dup key"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void notFound_returns404() {
        var req = new MockHttpServletRequest("GET", "/api/v1/payments/999");
        var resp = handler.handleNotFound(new EntityNotFoundException("Not found"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
