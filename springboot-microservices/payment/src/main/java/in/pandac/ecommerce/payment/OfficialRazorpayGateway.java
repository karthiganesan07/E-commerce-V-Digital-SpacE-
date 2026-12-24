package in.pandac.ecommerce.payment;

import com.razorpay.Entity;
import com.razorpay.Order;
import com.razorpay.Payment;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import com.razorpay.Utils;
import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class OfficialRazorpayGateway implements RazorpayGateway {

    private static final int MAX_TRANSIENT_ATTEMPTS = 2;
    private static final long RETRY_BACKOFF_MS = 450L;
    private static final int REFUND_POLL_ATTEMPTS = 2;
    private static final long REFUND_POLL_DELAY_MS = 1200L;

    private final RazorpayProperties properties;

    @Override
    public RazorpayOrderResult createOrder(
            long amountInPaise,
            String currency,
            String receipt,
            Integer orderId,
            String customerId
    ) {
        RazorpayClient client = buildClient();
        return executeWithTransientRetry("createOrder orderId=" + orderId, () -> {
            JSONObject orderRequest = new JSONObject();
            orderRequest.put("amount", amountInPaise);
            orderRequest.put("currency", currency);
            orderRequest.put("receipt", truncate(receipt != null ? receipt : ("ORD-" + orderId), 40));
            orderRequest.put("payment_capture", 1);

            JSONObject notes = new JSONObject();
            notes.put("deskforge_order_id", String.valueOf(orderId));
            if (customerId != null && !customerId.isBlank()) {
                notes.put("customer_id", customerId);
            }
            orderRequest.put("notes", notes);

            Order rzpOrder = client.orders.create(orderRequest);
            return new RazorpayOrderResult(
                    optString(rzpOrder, "id"),
                    optLong(rzpOrder, "amount", amountInPaise),
                    optString(rzpOrder, "currency"),
                    optString(rzpOrder, "status")
            );
        }, "Unable to create Razorpay checkout order");
    }

    @Override
    public RazorpayPaymentDetails fetchPayment(String razorpayPaymentId) {
        RazorpayClient client = buildClient();
        return executeWithTransientRetry("fetchPayment paymentId=" + razorpayPaymentId, () -> {
            Payment payment = client.payments.fetch(razorpayPaymentId);
            String st = optString(payment, "status");
            Object capturedObj = payment.has("captured") ? payment.get("captured") : Boolean.FALSE;
            boolean captured = Boolean.TRUE.equals(capturedObj) || "captured".equalsIgnoreCase(st);
            return new RazorpayPaymentDetails(
                    optString(payment, "id"),
                    optString(payment, "order_id"),
                    optLong(payment, "amount", 0L),
                    optString(payment, "currency"),
                    st,
                    captured,
                    optLong(payment, "amount_refunded", 0L),
                    optString(payment, "refund_status"),
                    optString(payment, "error_code"),
                    optString(payment, "error_description")
            );
        }, "Unable to verify payment with Razorpay");
    }

    @Override
    public List<RazorpayRefundResult> fetchRefundsForPayment(String razorpayPaymentId) {
        RazorpayClient client = buildClient();
        return executeWithTransientRetry("fetchRefunds paymentId=" + razorpayPaymentId, () -> {
            List<Refund> rawRefunds = client.payments.fetchAllRefunds(razorpayPaymentId);
            List<RazorpayRefundResult> results = new ArrayList<>();
            if (rawRefunds != null) {
                for (Refund refund : rawRefunds) {
                    results.add(toRefundResult(refund));
                }
            }
            return results;
        }, "Unable to fetch existing Razorpay refunds");
    }

    @Override
    public RazorpayRefundResult fetchRefund(String razorpayPaymentId, String refundId) {
        RazorpayClient client = buildClient();
        return executeWithTransientRetry("fetchRefund refundId=" + refundId, () -> {
            Refund refund = client.payments.fetchRefund(razorpayPaymentId, refundId);
            return toRefundResult(refund);
        }, "Unable to verify Razorpay refund status");
    }

    @Override
    public boolean verifyPaymentSignature(
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature
    ) {
        if (!properties.isConfigured() || razorpayOrderId == null || razorpayPaymentId == null || razorpaySignature == null) {
            return false;
        }
        try {
            JSONObject options = new JSONObject();
            options.put("razorpay_order_id", razorpayOrderId);
            options.put("razorpay_payment_id", razorpayPaymentId);
            options.put("razorpay_signature", razorpaySignature);
            return Utils.verifyPaymentSignature(options, properties.getKeySecret());
        } catch (RazorpayException ex) {
            log.warn("Razorpay signature verification failed: {}", ex.getMessage());
            return false;
        }
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String webhookSignature) {
        String secret = properties.resolveWebhookSecret();
        if (secret == null || secret.isBlank() || rawPayload == null || webhookSignature == null || webhookSignature.isBlank()) {
            return false;
        }
        try {
            return Utils.verifyWebhookSignature(rawPayload, webhookSignature, secret);
        } catch (RazorpayException ex) {
            log.warn("Razorpay webhook signature verification failed: {}", ex.getMessage());
            return false;
        }
    }

    @Override
    public RazorpayRefundResult refundPayment(
            String razorpayPaymentId,
            long amountInPaise,
            String receipt,
            String reason
    ) {
        RazorpayClient client = buildClient();
        String safeReceipt = truncate(receipt != null && !receipt.isBlank() ? receipt : ("DF-REF-" + razorpayPaymentId), 40);

        // Idempotency guard: check if Razorpay already has a processed or in-flight refund before issuing a new one
        Optional<RazorpayRefundResult> existing = findExistingMatchingRefund(razorpayPaymentId, amountInPaise, safeReceipt);
        if (existing.isPresent()) {
            log.info("Reusing existing Razorpay refund id={} paymentId={} status={}",
                    existing.get().refundId(), razorpayPaymentId, existing.get().status());
            return pollIfPending(razorpayPaymentId, existing.get());
        }

        JSONObject refundRequest = new JSONObject();
        refundRequest.put("amount", amountInPaise);
        refundRequest.put("speed", "normal");
        refundRequest.put("receipt", safeReceipt);
        if (reason != null && !reason.isBlank()) {
            JSONObject notes = new JSONObject();
            notes.put("reason", truncate(reason.trim(), 250));
            refundRequest.put("notes", notes);
        }

        RazorpayException lastEx = null;
        for (int attempt = 1; attempt <= MAX_TRANSIENT_ATTEMPTS; attempt++) {
            try {
                Refund refund = RazorpayRefundSupport.executeRefundWithCompatibilityFallback(
                        client, razorpayPaymentId, refundRequest, amountInPaise, properties
                );
                RazorpayRefundResult created = toRefundResult(refund);
                log.info("Razorpay refund created id={} paymentId={} amountPaise={} status={}",
                        created.refundId(), razorpayPaymentId, created.amountInPaise(), created.status());
                return pollIfPending(razorpayPaymentId, created);
            } catch (RazorpayException ex) {
                lastEx = ex;
                String detail = describeException(ex);
                log.warn("Razorpay refund attempt {}/{} failed paymentId={} err={}",
                        attempt, MAX_TRANSIENT_ATTEMPTS, razorpayPaymentId, detail);

                // Always re-check Razorpay refunds before retrying to prevent duplicate refunds after ambiguous errors
                try {
                    Optional<RazorpayRefundResult> afterError = findExistingMatchingRefund(razorpayPaymentId, amountInPaise, safeReceipt);
                    if (afterError.isPresent()) {
                        log.info("Recovered existing Razorpay refund after error id={} paymentId={} status={}",
                                afterError.get().refundId(), razorpayPaymentId, afterError.get().status());
                        return pollIfPending(razorpayPaymentId, afterError.get());
                    }
                } catch (Exception lookupEx) {
                    log.warn("Could not reconcile Razorpay refunds after error paymentId={}: {}", razorpayPaymentId, errorText(lookupEx));
                }

                if (!isTransientError(ex) || attempt == MAX_TRANSIENT_ATTEMPTS) {
                    throw new BusinessException(RazorpayRefundSupport.formatRefundFailureMessage(
                            detail, amountInPaise, properties));
                }
                sleepQuietly(RETRY_BACKOFF_MS * attempt);
            }
        }
        throw new BusinessException("Razorpay refund failed: " + (lastEx != null ? describeException(lastEx) : "Unknown error"));
    }

    private Optional<RazorpayRefundResult> findExistingMatchingRefund(
            String razorpayPaymentId,
            long requestedPaise,
            String receipt
    ) {
        List<RazorpayRefundResult> refunds = fetchRefundsForPayment(razorpayPaymentId);
        long activeTotal = 0L;
        RazorpayRefundResult latestActive = null;
        for (RazorpayRefundResult r : refunds) {
            if (r.isFailed()) {
                continue;
            }
            if (receipt != null && receipt.equalsIgnoreCase(r.receipt())) {
                return Optional.of(r);
            }
            activeTotal += r.amountInPaise();
            latestActive = r;
        }
        if (latestActive != null && activeTotal >= requestedPaise) {
            return Optional.of(latestActive);
        }
        return Optional.empty();
    }

    private RazorpayRefundResult pollIfPending(String razorpayPaymentId, RazorpayRefundResult initial) {
        RazorpayRefundResult current = initial;
        for (int i = 0; i < REFUND_POLL_ATTEMPTS && current.isPendingOrProcessing() && current.refundId() != null; i++) {
            sleepQuietly(REFUND_POLL_DELAY_MS);
            try {
                current = fetchRefund(razorpayPaymentId, current.refundId());
                log.info("Polled Razorpay refund id={} status={}", current.refundId(), current.status());
            } catch (Exception ex) {
                log.warn("Refund status poll skipped refundId={} err={}", current.refundId(), errorText(ex));
                break;
            }
        }
        return current;
    }

    private <T> T executeWithTransientRetry(String opLabel, RazorpayCall<T> action, String userErrorPrefix) {
        RazorpayException lastEx = null;
        for (int attempt = 1; attempt <= MAX_TRANSIENT_ATTEMPTS; attempt++) {
            try {
                return action.run();
            } catch (RazorpayException ex) {
                lastEx = ex;
                String detail = describeException(ex);
                log.warn("Razorpay {} attempt {}/{} failed err={}", opLabel, attempt, MAX_TRANSIENT_ATTEMPTS, detail);
                if (!isTransientError(ex) || attempt == MAX_TRANSIENT_ATTEMPTS) {
                    throw new BusinessException(userErrorPrefix + ": " + detail);
                }
                sleepQuietly(RETRY_BACKOFF_MS * attempt);
            }
        }
        throw new BusinessException(userErrorPrefix + ": " + (lastEx != null ? describeException(lastEx) : "Unknown error"));
    }

    private boolean isTransientError(RazorpayException ex) {
        String msg = ex.getMessage() != null ? ex.getMessage().toLowerCase() : "";
        return msg.contains("timeout")
                || msg.contains("timed out")
                || msg.contains("connection reset")
                || msg.contains("access denied")
                || msg.contains("access is forbidden")
                || msg.contains("server_error")
                || msg.contains("gateway")
                || msg.contains("502")
                || msg.contains("503")
                || msg.contains("504");
    }

    private String describeException(RazorpayException ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isBlank()) {
            return "Unknown Razorpay API error";
        }
        if (msg.contains("Access Denied") || msg.contains("Access is forbidden")) {
            return msg + " (check IPv4 routing / API key IP allowlist)";
        }
        return msg;
    }

    private String errorText(Throwable ex) {
        if (ex instanceof BusinessException be && be.getMsg() != null && !be.getMsg().isBlank()) {
            return be.getMsg();
        }
        if (ex != null && ex.getMessage() != null && !ex.getMessage().isBlank()) {
            return ex.getMessage();
        }
        return ex != null ? ex.getClass().getSimpleName() : "Unknown error";
    }

    private RazorpayRefundResult toRefundResult(Refund refund) {
        return new RazorpayRefundResult(
                optString(refund, "id"),
                optString(refund, "payment_id"),
                optLong(refund, "amount", 0L),
                optString(refund, "currency"),
                optString(refund, "status"),
                optString(refund, "receipt"),
                optString(refund, "error_description")
        );
    }

    private String optString(Entity entity, String key) {
        if (entity == null || !entity.has(key)) {
            return null;
        }
        Object val = entity.get(key);
        if (val == null || JSONObject.NULL.equals(val)) {
            return null;
        }
        String s = String.valueOf(val).trim();
        return s.isEmpty() ? null : s;
    }

    private long optLong(Entity entity, String key, long defaultVal) {
        if (entity == null || !entity.has(key)) {
            return defaultVal;
        }
        Object val = entity.get(key);
        if (val == null || JSONObject.NULL.equals(val)) {
            return defaultVal;
        }
        if (val instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(val));
        } catch (NumberFormatException ignored) {
            return defaultVal;
        }
    }

    private String truncate(String val, int max) {
        if (val == null) return null;
        return val.length() <= max ? val : val.substring(0, max);
    }

    private void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    private RazorpayClient buildClient() {
        if (!properties.isConfigured()) {
            throw new BusinessException("Razorpay credentials are not configured.");
        }
        if (!properties.isTestMode()) {
            throw new BusinessException("V DigitaL SpacE Razorpay integration is locked to Test Mode.");
        }
        try {
            return new RazorpayClient(properties.getKeyId(), properties.getKeySecret());
        } catch (RazorpayException ex) {
            throw new BusinessException("Unable to initialize Razorpay SDK client: " + ex.getMessage());
        }
    }

    @FunctionalInterface
    private interface RazorpayCall<T> {
        T run() throws RazorpayException;
    }
}
