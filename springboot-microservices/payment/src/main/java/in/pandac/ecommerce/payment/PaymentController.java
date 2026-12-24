package in.pandac.ecommerce.payment;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService service;

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody @Valid PaymentRequest request
    ) {
        return ResponseEntity.ok(service.createPayment(request, idempotencyKey));
    }

    @GetMapping
    public ResponseEntity<List<PaymentResponse>> findAll() {
        return ResponseEntity.ok(service.findAll());
    }

    @GetMapping("/me")
    public ResponseEntity<List<PaymentResponse>> findMine(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId
    ) {
        return ResponseEntity.ok(service.findMyPayments(requesterId));
    }

    @GetMapping("/order/{orderId}")
    public ResponseEntity<List<PaymentResponse>> findByOrder(
            @PathVariable Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(service.findByOrderId(orderId, requesterId, requesterRole));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> findById(
            @PathVariable Integer id,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(service.findById(id, requesterId, requesterRole));
    }

    @PostMapping("/order/{orderId}/cod-collect")
    public ResponseEntity<PaymentResponse> collectCodPayment(
            @PathVariable Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String ref = body != null ? body.get("collectionReference") : null;
        return ResponseEntity.ok(service.collectCodPayment(orderId, requesterId, requesterRole, ref));
    }

    @PostMapping("/order/{orderId}/cod-cancel")
    public ResponseEntity<PaymentResponse> cancelCodPayment(
            @PathVariable Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(service.cancelUncollectedCodPayment(orderId, reason, requesterId, requesterRole));
    }

    @PostMapping("/{id}/refund")
    public ResponseEntity<PaymentResponse> refundPayment(
            @PathVariable Integer id,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(service.refundPayment(id, reason, requesterId, requesterRole));
    }
}
