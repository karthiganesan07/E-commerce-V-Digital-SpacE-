package in.pandac.ecommerce;

import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class OrderErrorHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void businessException_returns400() {
        var req = new MockHttpServletRequest("POST", "/api/v1/orders");
        var resp = handler.handleBusiness(new BusinessException("Invalid order"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().message()).isEqualTo("Invalid order");
    }

    @Test
    void conflict_returns409() {
        var req = new MockHttpServletRequest("POST", "/api/v1/orders");
        var resp = handler.handleConflict(new DataIntegrityViolationException("unique ref"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void notFound_returns404() {
        var req = new MockHttpServletRequest("GET", "/api/v1/orders/999");
        var resp = handler.handleNotFound(new EntityNotFoundException("No order"), req);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
