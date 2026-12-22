package in.pandac.ecommerce.order;

import in.pandac.ecommerce.admin.AdminAuditPublisher;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;
    private final AdminAuditPublisher auditPublisher;

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody @Valid OrderRequest request
    ) {
        return ResponseEntity.ok(service.createOrder(request, idempotencyKey, requesterId, requesterRole));
    }

    @GetMapping
    public ResponseEntity<List<OrderResponse>> findAll(
            @RequestParam(required = false) OrderStatus status
    ) {
        return ResponseEntity.ok(service.findAllOrders(status));
    }

    @GetMapping("/me")
    public ResponseEntity<List<OrderResponse>> findMine(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId
    ) {
        return ResponseEntity.ok(service.findMyOrders(requesterId));
    }

    @GetMapping("/{order-id}")
    public ResponseEntity<OrderResponse> findById(
            @PathVariable("order-id") Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(service.findById(orderId, requesterId, requesterRole));
    }

    @PostMapping("/{order-id}/cancel")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable("order-id") Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) OrderCancelRequest body
    ) {
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(service.cancelOrder(orderId, reason, requesterId, requesterRole));
    }

    @PostMapping("/{order-id}/prepare-payment")
    public ResponseEntity<OrderResponse> preparePayment(
            @PathVariable("order-id") Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(service.preparePayment(orderId, requesterId, requesterRole));
    }

    @PostMapping("/{order-id}/payment-result")
    public ResponseEntity<OrderResponse> applyPaymentResult(
            @PathVariable("order-id") Integer orderId,
            @RequestBody ExternalPaymentResultRequest body
    ) {
        return ResponseEntity.ok(service.applyExternalPaymentResult(
                orderId,
                body != null ? body.status() : "FAILED",
                body != null ? body.paymentId() : null,
                body != null ? body.reason() : null
        ));
    }

    @PatchMapping("/{order-id}/status")
    public ResponseEntity<OrderResponse> updateStatus(
            @PathVariable("order-id") Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String actorId,
            @RequestHeader(value = "X-User-Email", required = false) String actorEmail,
            @RequestBody @Valid OrderStatusUpdateRequest body
    ) {
        OrderResponse updated = service.updateStatus(orderId, body.status(), body.reason());
        auditPublisher.publish(actorId, actorEmail, "UPDATE_ORDER_STATUS", "ORDER",
                String.valueOf(orderId), null,
                "Status -> " + updated.status() + (body.reason() != null ? " (" + body.reason() + ")" : ""));
        return ResponseEntity.ok(updated);
    }

    public record ExternalPaymentResultRequest(
            String status,
            Integer paymentId,
            String reason
    ) {}
}
