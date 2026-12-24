package in.pandac.ecommerce.handler;

import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.ProductPurchaseException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.HashMap;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorized(UnauthorizedException exp, HttpServletRequest req) {
        return build(HttpStatus.UNAUTHORIZED, exp.getMessage(), req, null);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ErrorResponse> handleForbidden(ForbiddenException exp, HttpServletRequest req) {
        return build(HttpStatus.FORBIDDEN, exp.getMessage(), req, null);
    }

    @ExceptionHandler(ProductPurchaseException.class)
    public ResponseEntity<ErrorResponse> handlePurchase(ProductPurchaseException exp, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, exp.getMessage(), req, null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException exp, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, exp.getMessage(), req, null);
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(EntityNotFoundException exp, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, exp.getMessage(), req, null);
    }

    @ExceptionHandler({ConflictException.class, DataIntegrityViolationException.class})
    public ResponseEntity<ErrorResponse> handleConflict(Exception exp, HttpServletRequest req) {
        String msg = (exp instanceof ConflictException)
                ? exp.getMessage()
                : "Request conflicts with existing data constraints.";
        return build(HttpStatus.CONFLICT, msg, req, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException exp, HttpServletRequest req) {
        var fieldErrors = new HashMap<String, String>();
        exp.getBindingResult().getAllErrors().forEach(error -> {
            var fieldName = ((FieldError) error).getField();
            var errorMessage = error.getDefaultMessage();
            fieldErrors.put(fieldName, errorMessage);
        });
        return build(HttpStatus.BAD_REQUEST, "Validation failed.", req, fieldErrors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException exp, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, "Malformed request body.", req, null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException exp, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, "Resource not found.", req, null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException exp,
            HttpServletRequest req
    ) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, exp.getMessage(), req, null);
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleBadRequestParams(Exception exp, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, exp.getMessage(), req, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception exp, HttpServletRequest req) {
        log.error("Unhandled exception on path={}", req.getRequestURI(), exp);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.", req, null);
    }

    private ResponseEntity<ErrorResponse> build(
            HttpStatus status,
            String message,
            HttpServletRequest req,
            HashMap<String, String> fieldErrors
    ) {
        var body = ErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                message,
                req.getRequestURI(),
                MDC.get("correlationId"),
                fieldErrors
        );
        return ResponseEntity.status(status).body(body);
    }
}
