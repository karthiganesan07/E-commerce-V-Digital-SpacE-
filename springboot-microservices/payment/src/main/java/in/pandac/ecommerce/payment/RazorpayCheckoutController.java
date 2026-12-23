package in.pandac.ecommerce.payment;

import in.pandac.ecommerce.payment.RazorpayDtos.CreateRazorpayOrderRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.CreateRazorpayOrderResponse;
import in.pandac.ecommerce.payment.RazorpayDtos.FailRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.RetryRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.VerifyRazorpayPaymentRequest;
import in.pandac.ecommerce.payment.RazorpayDtos.WebhookAckResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments/razorpay")
@RequiredArgsConstructor
public class RazorpayCheckoutController {

    private final RazorpayService razorpayService;

    @PostMapping("/order")
    public ResponseEntity<CreateRazorpayOrderResponse> createOrder(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestBody @Valid CreateRazorpayOrderRequest request
    ) {
        return ResponseEntity.ok(razorpayService.createRazorpayOrder(request, idempotencyKey, userId, userRole));
    }

    @PostMapping("/verify")
    public ResponseEntity<PaymentResponse> verifyPayment(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestBody @Valid VerifyRazorpayPaymentRequest request
    ) {
        return ResponseEntity.ok(razorpayService.verifyAndCompletePayment(request, userId, userRole));
    }

    @PostMapping("/fail")
    public ResponseEntity<PaymentResponse> failPayment(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestBody @Valid FailRazorpayPaymentRequest request
    ) {
        return ResponseEntity.ok(razorpayService.recordFailedPayment(request, userId, userRole));
    }

    @PostMapping("/retry")
    public ResponseEntity<CreateRazorpayOrderResponse> retryPayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestBody @Valid RetryRazorpayPaymentRequest request
    ) {
        return ResponseEntity.ok(razorpayService.retryPayment(request, idempotencyKey, userId, userRole));
    }

    @PostMapping("/webhook")
    public ResponseEntity<WebhookAckResponse> handleWebhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId,
            @RequestBody(required = false) String rawPayload
    ) {
        return ResponseEntity.ok(razorpayService.processWebhook(rawPayload, signature, eventId));
    }
}
