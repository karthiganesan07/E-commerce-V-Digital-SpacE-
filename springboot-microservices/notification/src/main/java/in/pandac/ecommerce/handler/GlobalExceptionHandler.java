package in.pandac.ecommerce.handler;

import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.NotificationNotFoundException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorized(UnauthorizedException exp, HttpServletRequest req) {
        return build(HttpStatus.UNAUTHORIZED, exp.getMessage(), req);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ErrorResponse> handleForbidden(ForbiddenException exp, HttpServletRequest req) {
        return build(HttpStatus.FORBIDDEN, exp.getMessage(), req);
    }

    @ExceptionHandler(NotificationNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NotificationNotFoundException exp, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, exp.getMessage(), req);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException exp, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, "Resource not found.", req);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception exp, HttpServletRequest req) {
        log.error("Unhandled notification exception path={}", req.getRequestURI(), exp);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.", req);
    }

    private ResponseEntity<ErrorResponse> build(HttpStatus status, String message, HttpServletRequest req) {
        var body = ErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                message,
                req.getRequestURI(),
                MDC.get("correlationId"),
                null
        );
        return ResponseEntity.status(status).body(body);
    }
}
