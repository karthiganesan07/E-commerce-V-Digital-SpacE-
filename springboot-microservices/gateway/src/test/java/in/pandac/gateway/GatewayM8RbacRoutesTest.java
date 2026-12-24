package in.pandac.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.gateway.filter.GatewayErrorWriter;
import in.pandac.gateway.filter.JwtAuthRbacGlobalFilter;
import in.pandac.gateway.filter.JwtTokenVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayM8RbacRoutesTest {

    private static final byte[] RAW_KEY = new byte[48];
    private static final String BASE64_KEY = Base64.getEncoder().encodeToString(RAW_KEY);

    private JwtAuthRbacGlobalFilter filter;

    @BeforeEach
    void setUp() {
        var om = new ObjectMapper();
        var verifier = new JwtTokenVerifier(BASE64_KEY, om);
        var writer = new GatewayErrorWriter(om);
        filter = new JwtAuthRbacGlobalFilter(verifier, writer, "http://localhost:5174");
    }

    private String makeToken(String sub, String email, String role) throws Exception {
        var enc = Base64.getUrlEncoder().withoutPadding();
        String h = enc.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        long exp = Instant.now().getEpochSecond() + 600;
        String p = enc.encodeToString(("{\"sub\":\"" + sub + "\",\"email\":\"" + email + "\",\"role\":\"" + role + "\",\"exp\":" + exp + "}").getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(RAW_KEY, "HmacSHA256"));
        String s = enc.encodeToString(mac.doFinal((h + "." + p).getBytes(StandardCharsets.UTF_8)));
        return h + "." + p + "." + s;
    }

    @Test
    void customerIsBlocked403OnAllAdminAndAiAdminRoutes() throws Exception {
        String token = makeToken("c1", "cust@example.com", "CUSTOMER");
        for (String path : new String[]{
                "/api/v1/admin/analytics",
                "/api/v1/admin/invoices",
                "/api/v1/admin/export/orders.csv",
                "/api/v1/admin/audit-logs",
                "/api/v1/ai/admin/summary",
                "/api/v1/products/low-stock"
        }) {
            var req = MockServerHttpRequest.get(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            var exchange = MockServerWebExchange.from(req);
            filter.filter(exchange, e -> Mono.empty()).block();
            assertThat(exchange.getResponse().getStatusCode())
                    .as("CUSTOMER must receive 403 on %s", path)
                    .isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void adminPassesAdminAnalyticsRouteWithInjectedRoleHeader() throws Exception {
        String token = makeToken("admin-1", "admin@example.com", "ADMIN");
        var capturedRole = new AtomicReference<String>();
        var req = MockServerHttpRequest.get("/api/v1/admin/analytics")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        var exchange = MockServerWebExchange.from(req);

        filter.filter(exchange, e -> {
            capturedRole.set(e.getRequest().getHeaders().getFirst("X-User-Role"));
            return Mono.empty();
        }).block();

        assertThat(exchange.getResponse().getStatusCode()).isNull();
        assertThat(capturedRole.get()).isEqualTo("ADMIN");
    }

    @Test
    void notificationsRequiresAuth401_andPublicAiStripsSpoofedHeaders() throws Exception {
        var notifEx = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/notifications"));
        filter.filter(notifEx, e -> Mono.empty()).block();
        assertThat(notifEx.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        var invUnauthEx = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/invoices/me"));
        filter.filter(invUnauthEx, e -> Mono.empty()).block();
        assertThat(invUnauthEx.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        String customerToken = makeToken("cust-inv", "inv@example.com", "CUSTOMER");
        var capturedUserId = new AtomicReference<String>();
        var invCustReq = MockServerHttpRequest.get("/api/v1/invoices/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken);
        var invCustEx = MockServerWebExchange.from(invCustReq);
        filter.filter(invCustEx, e -> {
            capturedUserId.set(e.getRequest().getHeaders().getFirst("X-User-Id"));
            return Mono.empty();
        }).block();
        assertThat(invCustEx.getResponse().getStatusCode()).isNull();
        assertThat(capturedUserId.get()).isEqualTo("cust-inv");

        var capturedSpoofed = new AtomicReference<String>("unexpected");
        var recReq = MockServerHttpRequest.get("/api/v1/ai/recommendations")
                .header("X-User-Id", "spoofed-victim");
        var recEx = MockServerWebExchange.from(recReq);
        GatewayFilterChain chain = e -> {
            capturedSpoofed.set(e.getRequest().getHeaders().getFirst("X-User-Id"));
            return Mono.empty();
        };
        filter.filter(recEx, chain).block();
        assertThat(capturedSpoofed.get()).isNull();
    }

    @Test
    void internalRestoreStockAndCouponRedeemAreBlockedExternally403() throws Exception {
        String token = makeToken("admin-1", "admin@example.com", "ADMIN");
        for (String path : new String[]{
                "/api/v1/products/restore-stock",
                "/api/v1/coupons/redeem",
                "/api/v1/orders/42/payment-result"
        }) {
            var req = MockServerHttpRequest.post(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            var exchange = MockServerWebExchange.from(req);
            filter.filter(exchange, e -> Mono.empty()).block();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void razorpayConfigAndWebhookArePublicWhileCustomerCanInitiateRazorpayCheckout() throws Exception {
        var configReq = MockServerHttpRequest.get("/api/v1/payments/razorpay/config");
        var configEx = MockServerWebExchange.from(configReq);
        AtomicBoolean configPassed = new AtomicBoolean(false);
        filter.filter(configEx, e -> {
            configPassed.set(true);
            return Mono.empty();
        }).block();
        assertThat(configPassed.get()).isTrue();

        var webhookReq = MockServerHttpRequest.post("/api/v1/payments/razorpay/webhook");
        var webhookEx = MockServerWebExchange.from(webhookReq);
        AtomicBoolean webhookPassed = new AtomicBoolean(false);
        filter.filter(webhookEx, e -> {
            webhookPassed.set(true);
            return Mono.empty();
        }).block();
        assertThat(webhookPassed.get()).isTrue();

        String customerToken = makeToken("cust-2", "cust2@example.com", "CUSTOMER");
        for (String path : new String[]{
                "/api/v1/payments/razorpay/order",
                "/api/v1/payments/razorpay/verify",
                "/api/v1/payments/razorpay/fail",
                "/api/v1/payments/razorpay/retry",
                "/api/v1/orders/42/prepare-payment"
        }) {
            var req = MockServerHttpRequest.post(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken);
            var ex = MockServerWebExchange.from(req);
            AtomicReference<String> userIdHeader = new AtomicReference<>();
            filter.filter(ex, e -> {
                userIdHeader.set(e.getRequest().getHeaders().getFirst("X-User-Id"));
                return Mono.empty();
            }).block();
            assertThat(ex.getResponse().getStatusCode()).isNull();
            assertThat(userIdHeader.get()).isEqualTo("cust-2");
        }
    }

    @Test
    void phaseBRoutesEnforceRbacInternalBlockingAndVerifiedClaimPropagation() throws Exception {
        String custToken = makeToken("c-pb", "c@example.com", "CUSTOMER");
        for (String blocked : new String[]{
                "/api/v1/internal/billing/invoice-by-order/1/pdf",
                "/api/v1/bulk-pricing/quote"
        }) {
            var req = blocked.contains("quote")
                    ? MockServerHttpRequest.post(blocked).header(HttpHeaders.AUTHORIZATION, "Bearer " + custToken)
                    : MockServerHttpRequest.get(blocked).header(HttpHeaders.AUTHORIZATION, "Bearer " + custToken);
            var ex = MockServerWebExchange.from(req);
            filter.filter(ex, e -> Mono.empty()).block();
            assertThat(ex.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        for (String adminOnly : new String[]{
                "/api/v1/bulk-pricing",
                "/api/v1/admin/returns",
                "/api/v1/admin/orders/1/collect-cod"
        }) {
            var req = adminOnly.contains("collect-cod")
                    ? MockServerHttpRequest.post(adminOnly).header(HttpHeaders.AUTHORIZATION, "Bearer " + custToken)
                    : MockServerHttpRequest.get(adminOnly).header(HttpHeaders.AUTHORIZATION, "Bearer " + custToken);
            var ex = MockServerWebExchange.from(req);
            filter.filter(ex, e -> Mono.empty()).block();
            assertThat(ex.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        // Spoofed X-User-Verified is stripped and public preview route succeeds
        AtomicReference<String> spoofedVerified = new AtomicReference<>("leftover");
        var pubEx = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/bulk-pricing/product/10")
                        .header("X-User-Verified", "true")
        );
        filter.filter(pubEx, e -> {
            spoofedVerified.set(e.getRequest().getHeaders().getFirst("X-User-Verified"));
            return Mono.empty();
        }).block();
        assertThat(pubEx.getResponse().getStatusCode()).isNull();
        assertThat(spoofedVerified.get()).isNull();
    }
}
