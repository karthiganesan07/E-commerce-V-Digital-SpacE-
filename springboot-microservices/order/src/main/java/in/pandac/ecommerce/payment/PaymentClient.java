package in.pandac.ecommerce.payment;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.Map;

@FeignClient(
        name = "payment-service",
        contextId = "paymentClient",
        url = "${application.config.payment-url}"
)
public interface PaymentClient {

    @PostMapping
    PaymentGatewayResponse requestOrderPayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody PaymentRequest request
    );

    @GetMapping("/{id}")
    PaymentGatewayResponse findById(
            @PathVariable("id") Integer id,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    );

    @PostMapping("/{id}/refund")
    PaymentGatewayResponse refundPayment(
            @PathVariable("id") Integer id,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody Map<String, String> body
    );

    @PostMapping("/order/{orderId}/cod-collect")
    PaymentGatewayResponse collectCodPayment(
            @PathVariable("orderId") Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) Map<String, String> body
    );

    @PostMapping("/order/{orderId}/cod-cancel")
    PaymentGatewayResponse cancelCodPayment(
            @PathVariable("orderId") Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) Map<String, String> body
    );
}
