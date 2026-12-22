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
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthRbacGlobalFilterTest {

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

    private String makeToken(String sub, String email, String role, long expOffsetSec) throws Exception {
        var enc = Base64.getUrlEncoder().withoutPadding();
        String h = enc.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        long exp = Instant.now().getEpochSecond() + expOffsetSec;
        String p = enc.encodeToString(("{\"sub\":\"" + sub + "\",\"email\":\"" + email + "\",\"role\":\"" + role + "\",\"exp\":" + exp + "}").getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(RAW_KEY, "HmacSHA256"));
        String s = enc.encodeToString(mac.doFinal((h + "." + p).getBytes(StandardCharsets.UTF_8)));
        return h + "." + p + "." + s;
    }

    @Test
    void protectedEndpointWithoutToken_returns401() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/orders"));
        GatewayFilterChain chain = e -> Mono.empty();

        filter.filter(exchange, chain).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void customerCallingAdminEndpoint_returns403() throws Exception {
        String token = makeToken("u1", "c@example.com", "CUSTOMER", 600);
        var req = MockServerHttpRequest.get("/api/v1/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        var exchange = MockServerWebExchange.from(req);
        GatewayFilterChain chain = e -> Mono.empty();

        filter.filter(exchange, chain).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void adminCallingAdminEndpoint_passesAndInjectsTrustedHeaders() throws Exception {
        String token = makeToken("a1", "admin@example.com", "ADMIN", 600);
        var req = MockServerHttpRequest.get("/api/v1/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-User-Role", "FAKE_SPOOF");
        var exchange = MockServerWebExchange.from(req);
        var capturedRole = new AtomicReference<String>();
        var capturedId = new AtomicReference<String>();
        GatewayFilterChain chain = e -> {
            capturedRole.set(e.getRequest().getHeaders().getFirst("X-User-Role"));
            capturedId.set(e.getRequest().getHeaders().getFirst("X-User-Id"));
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
        assertThat(capturedRole.get()).isEqualTo("ADMIN");
        assertThat(capturedId.get()).isEqualTo("a1");
    }

    @Test
    void crossOriginRefresh_isBlocked403() {
        var req = MockServerHttpRequest.post("/api/v1/auth/refresh")
                .header(HttpHeaders.ORIGIN, "http://evil.example");
        var exchange = MockServerWebExchange.from(req);

        filter.filter(exchange, e -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void internalPurchaseEndpoint_isBlockedExternally403() throws Exception {
        String token = makeToken("a1", "admin@example.com", "ADMIN", 600);
        var req = MockServerHttpRequest.post("/api/v1/products/purchase")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        var exchange = MockServerWebExchange.from(req);

        filter.filter(exchange, e -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void eurekaAndSensitiveActuatorEndpoints_areBlocked403() {
        for (String path : new String[]{
                "/eureka/web",
                "/eureka/apps",
                "/actuator/prometheus",
                "/actuator/metrics",
                "/actuator/env",
                "/actuator/gateway/routes",
                "/actuator/flyway"
        }) {
            var exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path));
            filter.filter(exchange, e -> Mono.empty()).block();
            assertThat(exchange.getResponse().getStatusCode())
                    .as("Must block infrastructure path %s", path)
                    .isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void spoofedInternalTokenIsStrippedAndConfiguredTokenInjected() {
        var om = new ObjectMapper();
        var secFilter = new JwtAuthRbacGlobalFilter(
                new JwtTokenVerifier(BASE64_KEY, om),
                new GatewayErrorWriter(om),
                "http://localhost:5174",
                "real-internal-secret-token"
        );
        var captured = new AtomicReference<String>();
        var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/products")
                        .header("X-Internal-Service-Token", "spoofed-value")
        );
        secFilter.filter(exchange, e -> {
            captured.set(e.getRequest().getHeaders().getFirst("X-Internal-Service-Token"));
            return Mono.empty();
        }).block();
        assertThat(captured.get()).isEqualTo("real-internal-secret-token");
    }

    @Test
    void expiredJwt_returns401() throws Exception {
        String expired = makeToken("u1", "c@example.com", "CUSTOMER", -120);
        var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/orders/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired)
        );
        filter.filter(exchange, e -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void invalidTamperedAndAlgNoneJwt_returns401() throws Exception {
        String valid = makeToken("u1", "c@example.com", "CUSTOMER", 600);
        String tampered = valid.substring(0, valid.length() - 3) + "XYZ";
        var enc = Base64.getUrlEncoder().withoutPadding();
        String algNoneHeader = enc.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = enc.encodeToString(("{\"sub\":\"a1\",\"email\":\"a@b.com\",\"role\":\"ADMIN\",\"exp\":" + (Instant.now().getEpochSecond() + 600) + "}").getBytes(StandardCharsets.UTF_8));
        String algNone = algNoneHeader + "." + payload + ".";

        for (String bad : new String[]{"not-a-jwt", tampered, algNone}) {
            var exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/v1/orders/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + bad)
            );
            filter.filter(exchange, e -> Mono.empty()).block();
            assertThat(exchange.getResponse().getStatusCode())
                    .as("Invalid token must return 401")
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
        }
    }
}
