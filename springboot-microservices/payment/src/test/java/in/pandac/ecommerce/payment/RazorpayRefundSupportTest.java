package in.pandac.ecommerce.payment;

import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.exception.BusinessException;
import in.pandac.ecommerce.payment.RazorpayRefundSupport.MerchantBalance;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RazorpayRefundSupportTest {

    private RazorpayProperties testProps() {
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_unitcheck123");
        props.setKeySecret("unit_secret");
        props.setMode("TEST");
        props.setCurrency("INR");
        return props;
    }

    private JSONObject fullRequest(long amountPaise) {
        JSONObject req = new JSONObject();
        req.put("amount", amountPaise);
        req.put("speed", "normal");
        req.put("receipt", "DF-REF-2310");
        req.put("notes", new JSONObject().put("reason", "Cancelled by customer"));
        return req;
    }

    private Refund sampleRefund(String id, long amountPaise) {
        return new Refund(new JSONObject()
                .put("id", id)
                .put("payment_id", "pay_UF6b69Q7BEQDOS")
                .put("amount", amountPaise)
                .put("currency", "INR")
                .put("status", "processed")
                .put("receipt", "DF-REF-2310"));
    }

    @Test
    void primaryRefundSucceeds_skipsBalanceCheckAndMinimalRetry() throws Exception {
        AtomicInteger balanceCalls = new AtomicInteger(0);
        AtomicInteger refundCalls = new AtomicInteger(0);

        Refund result = RazorpayRefundSupport.executeRefundWithCompatibilityFallback(
                (pid, params) -> {
                    refundCalls.incrementAndGet();
                    return sampleRefund("rfnd_ok_1", 12999L);
                },
                "pay_UF6b69Q7BEQDOS",
                fullRequest(12999L),
                12999L,
                testProps(),
                props -> {
                    balanceCalls.incrementAndGet();
                    return Optional.of(new MerchantBalance(50000L, 0L, "INR"));
                }
        );

        assertThat((String) result.get("id")).isEqualTo("rfnd_ok_1");
        assertThat(refundCalls.get()).isEqualTo(1);
        assertThat(balanceCalls.get()).isZero();
    }

    @Test
    void invalidRequestWithZeroTestBalance_surfacesActionableMessageAndSkipsSecondPost() {
        AtomicInteger refundCalls = new AtomicInteger(0);

        assertThatThrownBy(() -> RazorpayRefundSupport.executeRefundWithCompatibilityFallback(
                (pid, params) -> {
                    refundCalls.incrementAndGet();
                    throw new RazorpayException("BAD_REQUEST_ERROR:invalid request sent", new JSONObject()
                            .put("code", "BAD_REQUEST_ERROR")
                            .put("description", "invalid request sent"), 400);
                },
                "pay_UF6b69Q7BEQDOS",
                fullRequest(12999L),
                12999L,
                testProps(),
                props -> Optional.of(new MerchantBalance(0L, 0L, "INR"))
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    String msg = ((BusinessException) ex).getMsg();
                    assertThat(msg).contains("insufficient Razorpay Test Mode merchant balance");
                    assertThat(msg).contains("0.00");
                    assertThat(msg).contains("129.99");
                    assertThat(msg).contains("Refund Credits");
                    assertThat(msg).contains("Retry Refund");
                });

        assertThat(refundCalls.get()).isEqualTo(1);
    }

    @Test
    void invalidRequestWithPartialRefundCreditsStillShort_calculatesCombinedAvailable() {
        assertThatThrownBy(() -> RazorpayRefundSupport.executeRefundWithCompatibilityFallback(
                (pid, params) -> {
                    throw new RazorpayException("BAD_REQUEST_ERROR:invalid request sent");
                },
                "pay_UF6b69Q7BEQDOS",
                fullRequest(12999L),
                12999L,
                testProps(),
                props -> Optional.of(new MerchantBalance(5000L, 2000L, "INR"))
        ))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getMsg()).contains("70.00"));
    }

    @Test
    void invalidRequestWithSufficientBalance_retriesOnceWithAmountOnlyMinimalPayload() throws Exception {
        List<JSONObject> payloads = new ArrayList<>();

        Refund result = RazorpayRefundSupport.executeRefundWithCompatibilityFallback(
                (pid, params) -> {
                    payloads.add(new JSONObject(params.toString()));
                    if (payloads.size() == 1) {
                        throw new RazorpayException("BAD_REQUEST_ERROR:invalid request sent");
                    }
                    return sampleRefund("rfnd_min_1", 5000L);
                },
                "pay_UF6b69Q7BEQDOS",
                fullRequest(5000L),
                5000L,
                testProps(),
                props -> Optional.of(new MerchantBalance(50000L, 0L, "INR"))
        );

        assertThat((String) result.get("id")).isEqualTo("rfnd_min_1");
        assertThat(payloads).hasSize(2);
        assertThat(payloads.get(1).getLong("amount")).isEqualTo(5000L);
        assertThat(payloads.get(1).has("speed")).isFalse();
        assertThat(payloads.get(1).has("receipt")).isFalse();
        assertThat(payloads.get(1).has("notes")).isFalse();
    }

    @Test
    void nonInvalidRequestError_rethrowsOriginalRazorpayException() {
        assertThatThrownBy(() -> RazorpayRefundSupport.executeRefundWithCompatibilityFallback(
                (pid, params) -> {
                    throw new RazorpayException("BAD_REQUEST_ERROR:Access Denied");
                },
                "pay_UF6b69Q7BEQDOS",
                fullRequest(12999L),
                12999L,
                testProps(),
                props -> Optional.of(new MerchantBalance(0L, 0L, "INR"))
        ))
                .isInstanceOf(RazorpayException.class)
                .hasMessageContaining("Access Denied");
    }
}
