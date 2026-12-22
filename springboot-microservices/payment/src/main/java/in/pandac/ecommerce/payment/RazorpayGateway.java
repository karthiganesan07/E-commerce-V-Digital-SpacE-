package in.pandac.ecommerce.payment;

import java.util.List;

public interface RazorpayGateway {

    RazorpayOrderResult createOrder(long amountInPaise, String currency, String receipt, Integer orderId, String customerId);

    RazorpayPaymentDetails fetchPayment(String razorpayPaymentId);

    List<RazorpayRefundResult> fetchRefundsForPayment(String razorpayPaymentId);

    RazorpayRefundResult fetchRefund(String razorpayPaymentId, String refundId);

    boolean verifyPaymentSignature(String razorpayOrderId, String razorpayPaymentId, String razorpaySignature);

    boolean verifyWebhookSignature(String rawPayload, String webhookSignature);

    RazorpayRefundResult refundPayment(String razorpayPaymentId, long amountInPaise, String receipt, String reason);

    record RazorpayOrderResult(
            String razorpayOrderId,
            long amountInPaise,
            String currency,
            String status
    ) {}

    record RazorpayPaymentDetails(
            String razorpayPaymentId,
            String razorpayOrderId,
            long amountInPaise,
            String currency,
            String status,
            boolean captured,
            long amountRefundedPaise,
            String refundStatus,
            String errorCode,
            String errorDescription
    ) {
        public RazorpayPaymentDetails(
                String razorpayPaymentId,
                String razorpayOrderId,
                long amountInPaise,
                String currency,
                String status,
                boolean captured
        ) {
            this(razorpayPaymentId, razorpayOrderId, amountInPaise, currency, status, captured, 0L, null, null, null);
        }
    }

    record RazorpayRefundResult(
            String refundId,
            String paymentId,
            long amountInPaise,
            String currency,
            String status,
            String receipt,
            String failureReason
    ) {
        public boolean isProcessed() {
            return "processed".equalsIgnoreCase(status);
        }

        public boolean isFailed() {
            return "failed".equalsIgnoreCase(status);
        }

        public boolean isPendingOrProcessing() {
            return "pending".equalsIgnoreCase(status) || "processing".equalsIgnoreCase(status);
        }
    }
}
