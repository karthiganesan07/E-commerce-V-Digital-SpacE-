package in.pandac.ecommerce.payment;

import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;

@Slf4j
final class RazorpayRefundSupport {

    private static final URI BALANCE_URI = URI.create("https://api.razorpay.com/v1/balance");
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(4);

    @FunctionalInterface
    interface RefundInvoker {
        Refund call(String paymentId, JSONObject params) throws RazorpayException;
    }

    @FunctionalInterface
    interface BalanceFetcher {
        Optional<MerchantBalance> fetch(RazorpayProperties properties);
    }

    record MerchantBalance(long balancePaise, long refundCreditsPaise, String currency) {
        long totalAvailablePaise() {
            return Math.max(0L, balancePaise) + Math.max(0L, refundCreditsPaise);
        }
    }

    private RazorpayRefundSupport() {
    }

    static Refund executeRefundWithCompatibilityFallback(
            RazorpayClient client,
            String razorpayPaymentId,
            JSONObject fullRequest,
            long amountInPaise,
            RazorpayProperties properties
    ) throws RazorpayException {
        return executeRefundWithCompatibilityFallback(
                client.payments::refund,
                razorpayPaymentId,
                fullRequest,
                amountInPaise,
                properties,
                RazorpayRefundSupport::fetchMerchantBalance
        );
    }

    static Refund executeRefundWithCompatibilityFallback(
            RefundInvoker invoker,
            String razorpayPaymentId,
            JSONObject fullRequest,
            long amountInPaise,
            RazorpayProperties properties,
            BalanceFetcher balanceFetcher
    ) throws RazorpayException {
        try {
            return invoker.call(razorpayPaymentId, fullRequest);
        } catch (RazorpayException primaryEx) {
            String primaryDetail = extractDetail(primaryEx);
            if (!isInvalidRequestError(primaryDetail)) {
                throw primaryEx;
            }

            Optional<MerchantBalance> balanceOpt = balanceFetcher != null
                    ? balanceFetcher.fetch(properties)
                    : Optional.empty();
            if (balanceOpt.isPresent() && balanceOpt.get().totalAvailablePaise() < amountInPaise) {
                MerchantBalance bal = balanceOpt.get();
                log.warn("Razorpay refund blocked by insufficient merchant balance paymentId={} available={}Paise refundCredits={}Paise required={}Paise",
                        razorpayPaymentId, bal.balancePaise(), bal.refundCreditsPaise(), amountInPaise);
                throw new BusinessException(buildInsufficientBalanceMessage(bal, amountInPaise, properties));
            }

            // If merchant balance is sufficient (or unavailable), retry once with minimal payload (omitting speed/receipt/notes)
            if (hasOptionalFields(fullRequest)) {
                JSONObject minimalRequest = new JSONObject();
                minimalRequest.put("amount", amountInPaise);
                log.info("Retrying Razorpay refund with minimal payload (omitting speed/receipt/notes) paymentId={}", razorpayPaymentId);
                try {
                    return invoker.call(razorpayPaymentId, minimalRequest);
                } catch (RazorpayException fallbackEx) {
                    String fallbackDetail = extractDetail(fallbackEx);
                    if (!isInvalidRequestError(fallbackDetail)) {
                        throw fallbackEx;
                    }
                    throw new BusinessException(formatRefundFailureMessage(
                            fallbackDetail, amountInPaise, properties, balanceFetcher));
                }
            }

            throw new BusinessException(formatRefundFailureMessage(
                    primaryDetail, amountInPaise, properties, balanceFetcher));
        }
    }

    private static String extractDetail(RazorpayException ex) {
        if (ex == null) {
            return "";
        }
        if (ex.getMessage() != null && !ex.getMessage().isBlank()) {
            return ex.getMessage().trim();
        }
        String code = ex.getCode();
        String desc = ex.getDescription();
        if (code != null && desc != null) {
            return code.trim() + ":" + desc.trim();
        }
        return code != null ? code.trim() : (desc != null ? desc.trim() : "");
    }

    static String formatRefundFailureMessage(
            String rawDetail,
            long amountInPaise,
            RazorpayProperties properties
    ) {
        return formatRefundFailureMessage(rawDetail, amountInPaise, properties, RazorpayRefundSupport::fetchMerchantBalance);
    }

    static String formatRefundFailureMessage(
            String rawDetail,
            long amountInPaise,
            RazorpayProperties properties,
            BalanceFetcher balanceFetcher
    ) {
        String cleanDetail = (rawDetail != null && !rawDetail.isBlank()) ? rawDetail.trim() : "unknown gateway error";
        if (isInvalidRequestError(cleanDetail) && balanceFetcher != null) {
            Optional<MerchantBalance> balanceOpt = balanceFetcher.fetch(properties);
            if (balanceOpt.isPresent() && balanceOpt.get().totalAvailablePaise() < amountInPaise) {
                return buildInsufficientBalanceMessage(balanceOpt.get(), amountInPaise, properties);
            }
        }
        return cleanDetail.startsWith("Razorpay refund")
                ? cleanDetail
                : "Razorpay refund failed: " + cleanDetail;
    }

    static Optional<MerchantBalance> fetchMerchantBalance(RazorpayProperties properties) {
        if (properties == null || !properties.isConfigured()) {
            return Optional.empty();
        }
        try {
            String rawCreds = properties.getKeyId().trim() + ":" + properties.getKeySecret().trim();
            String basicAuth = "Basic " + Base64.getEncoder().encodeToString(rawCreds.getBytes(StandardCharsets.UTF_8));
            HttpClient http = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(HTTP_TIMEOUT)
                    .build();
            HttpRequest req = HttpRequest.newBuilder(BALANCE_URI)
                    .timeout(HTTP_TIMEOUT)
                    .header("Authorization", basicAuth)
                    .GET()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300 || resp.body() == null) {
                return Optional.empty();
            }
            JSONObject json = new JSONObject(resp.body());
            long balance = json.optLong("balance", -1L);
            if (balance < 0L) {
                return Optional.empty();
            }
            long refundCredits = Math.max(0L, json.optLong("refund_credits", 0L));
            String currency = json.optString("currency", "INR");
            return Optional.of(new MerchantBalance(balance, refundCredits, currency));
        } catch (Exception ex) {
            log.debug("Unable to fetch Razorpay balance diagnostic: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    static boolean isInvalidRequestError(String detail) {
        if (detail == null || detail.isBlank()) {
            return false;
        }
        String lower = detail.toLowerCase(Locale.ROOT);
        return lower.contains("bad_request_error") && lower.contains("invalid request sent");
    }

    private static boolean hasOptionalFields(JSONObject req) {
        return req != null && (req.has("speed") || req.has("receipt") || req.has("notes"));
    }

    private static String buildInsufficientBalanceMessage(
            MerchantBalance bal,
            long requiredPaise,
            RazorpayProperties properties
    ) {
        boolean testMode = properties != null && properties.isTestMode();
        long availablePaise = bal.totalAvailablePaise();
        long shortfallPaise = Math.max(100L, requiredPaise - availablePaise);
        // Estimate gross payment needed accounting for ~2% fee + buffer when funding via new test payment
        long suggestedCapturePaise = (long) Math.ceil(shortfallPaise / 0.96d);
        String modeLabel = testMode ? "Test Mode " : "";
        return String.format(
                Locale.ROOT,
                "Razorpay refund rejected due to insufficient Razorpay %smerchant balance (available: \u20b9%s, required: \u20b9%s). "
                        + "Captured funds were likely settled out of the Razorpay account balance; add Refund Credits or complete a Razorpay %spayment of at least \u20b9%s before clicking Retry Refund.",
                modeLabel,
                formatInr(availablePaise),
                formatInr(requiredPaise),
                modeLabel,
                formatInr(suggestedCapturePaise)
        );
    }

    private static String formatInr(long paise) {
        return String.format(Locale.ROOT, "%.2f", paise / 100.0d);
    }
}
