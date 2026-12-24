package in.pandac.ecommerce.customer;

import in.pandac.ecommerce.audit.AuditLogService;
import in.pandac.ecommerce.audit.AuditLogService.AuditLogRequest;
import in.pandac.ecommerce.auth.AuthDtos.GenericMessageResponse;
import in.pandac.ecommerce.auth.AuthDtos.ProfileUpdateRequest;
import in.pandac.ecommerce.auth.AuthService;
import in.pandac.ecommerce.exception.UnauthorizedException;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerService service;
    private final AuditLogService auditLogService;
    private final AuthService authService;

    public CustomerController(CustomerService service, AuditLogService auditLogService) {
        this(service, auditLogService, null);
    }

    @Autowired
    public CustomerController(
            CustomerService service,
            AuditLogService auditLogService,
            AuthService authService
    ) {
        this.service = service;
        this.auditLogService = auditLogService;
        this.authService = authService;
    }

    @GetMapping("/me")
    public ResponseEntity<CustomerResponse> getMe(
            @RequestHeader(value = "X-User-Id", required = false) String userId
    ) {
        if (userId == null || userId.isBlank()) {
            throw new UnauthorizedException("Authentication required.");
        }
        return ResponseEntity.ok(this.service.findById(userId));
    }

    @PutMapping("/me")
    public ResponseEntity<CustomerResponse> updateMe(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestBody @Valid ProfileUpdateRequest request
    ) {
        if (userId == null || userId.isBlank()) {
            throw new UnauthorizedException("Authentication required.");
        }
        return ResponseEntity.ok(this.service.updateProfile(userId, request));
    }

    @PostMapping("/me/resend-verification")
    public ResponseEntity<GenericMessageResponse> resendMyVerification(
            @RequestHeader(value = "X-User-Id", required = false) String userId
    ) {
        if (userId == null || userId.isBlank()) {
            throw new UnauthorizedException("Authentication required.");
        }
        if (authService == null) {
            return ResponseEntity.ok(new GenericMessageResponse("Verification service is unavailable."));
        }
        return ResponseEntity.ok(authService.resendVerificationForAuthenticatedUser(userId));
    }

    @PostMapping
    public ResponseEntity<String> createCustomer(
            @RequestBody @Valid CustomerRequest request
    ) {
        return ResponseEntity.ok(this.service.createCustomer(request));
    }

    @PutMapping
    public ResponseEntity<Void> updateCustomer(
            @RequestBody @Valid CustomerRequest request,
            @RequestHeader(value = "X-User-Id", required = false) String actorId,
            @RequestHeader(value = "X-User-Email", required = false) String actorEmail
    ) {
        this.service.updateCustomer(request);
        auditLogService.record(new AuditLogRequest(
                actorId, actorEmail, "UPDATE_CUSTOMER", "CUSTOMER", request.id(),
                null, "Updated profile for " + request.email(), null
        ), actorId, actorEmail);
        return ResponseEntity.accepted().build();
    }

    @GetMapping
    public ResponseEntity<List<CustomerResponse>> findAll() {
        return ResponseEntity.ok(this.service.findAllCustomers());
    }

    @GetMapping("/exists/{customer-id}")
    public ResponseEntity<Boolean> existsById(
            @PathVariable("customer-id") String customerId
    ) {
        return ResponseEntity.ok(this.service.existsById(customerId));
    }

    @GetMapping("/{customer-id}")
    public ResponseEntity<CustomerResponse> findById(
            @PathVariable("customer-id") String customerId
    ) {
        return ResponseEntity.ok(this.service.findById(customerId));
    }

    @DeleteMapping("/{customer-id}")
    public ResponseEntity<Void> delete(
            @PathVariable("customer-id") String customerId,
            @RequestHeader(value = "X-User-Id", required = false) String actorId,
            @RequestHeader(value = "X-User-Email", required = false) String actorEmail
    ) {
        this.service.deleteCustomer(customerId);
        auditLogService.record(new AuditLogRequest(
                actorId, actorEmail, "DELETE_CUSTOMER", "CUSTOMER", customerId,
                null, "Deleted customer " + customerId, null
        ), actorId, actorEmail);
        return ResponseEntity.accepted().build();
    }

}
