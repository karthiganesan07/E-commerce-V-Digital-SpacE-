package in.pandac.ecommerce.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public final class RazorpayDtos {

    private RazorpayDtos() {}

    public record CreateRazorpayOrderRequest(
            @NotNull(message = "Order ID is required")
            Integer orderId,
            String idempotencyKey
    ) {}

    public record CreateRazorpayOrderResponse(
            Integer paymentId,
            Integer orderId,
            String orderReference,
            String razorpayOrderId,
            BigDecimal amount,
            long amountInPaise,
            String currency,
            String keyId,
            String status,
            String mode
    ) {}

    public record VerifyRazorpayPaymentRequest(
            @NotNull(message = "Order ID is required")
            Integer orderId,
            @NotBlank(message = "Razorpay order ID is required")
            String razorpayOrderId,
            @NotBlank(message = "Razorpay payment ID is required")
            String razorpayPaymentId,
            @NotBlank(message = "Razorpay signature is required")
            String razorpaySignature
    ) {}

    public record FailRazorpayPaymentRequest(
            @NotNull(message = "Order ID is required")
            Integer orderId,
            String razorpayOrderId,
            String razorpayPaymentId,
            String errorCode,
            String errorDescription
    ) {}

    public record RetryRazorpayPaymentRequest(
            @NotNull(message = "Order ID is required")
            Integer orderId,
            String idempotencyKey
    ) {}

    public record WebhookAckResponse(
            String status,
            String event,
            String razorpayOrderId
    ) {}
}
