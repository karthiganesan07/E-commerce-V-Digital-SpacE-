package in.pandac.gateway.filter;

import in.pandac.gateway.filter.JwtTokenVerifier.VerifiedUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class JwtAuthRbacGlobalFilter implements GlobalFilter, Ordered {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_EMAIL = "X-User-Email";
    public static final String HEADER_USER_ROLE = "X-User-Role";
    public static final String HEADER_USER_VERIFIED = "X-User-Verified";
    public static final String HEADER_INTERNAL_TOKEN = "X-Internal-Service-Token";

    private final JwtTokenVerifier verifier;
    private final GatewayErrorWriter errorWriter;
    private final Set<String> allowedOrigins;
    private final String internalToken;

    public JwtAuthRbacGlobalFilter(
            JwtTokenVerifier verifier,
            GatewayErrorWriter errorWriter,
            String allowedOriginsCsv
    ) {
        this(verifier, errorWriter, allowedOriginsCsv, "");
    }

    @org.springframework.beans.factory.annotation.Autowired
    public JwtAuthRbacGlobalFilter(
            JwtTokenVerifier verifier,
            GatewayErrorWriter errorWriter,
            @Value("${app.cors.allowed-origins:http://localhost:5174}") String allowedOriginsCsv,
            @Value("${app.security.internal-token:}") String internalToken
    ) {
        this.verifier = verifier;
        this.errorWriter = errorWriter;
        this.allowedOrigins = Arrays.stream(allowedOriginsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.replaceAll("/+$", "").toLowerCase())
                .collect(Collectors.toSet());
        this.internalToken = internalToken != null ? internalToken.trim() : "";
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        HttpMethod method = exchange.getRequest().getMethod();
        String path = exchange.getRequest().getURI().getPath();

        // Always strip client-supplied identity and internal-auth headers to prevent spoofing
        ServerHttpRequest.Builder reqBuilder = exchange.getRequest().mutate()
                .headers(h -> {
                    h.remove(HEADER_USER_ID);
                    h.remove(HEADER_USER_EMAIL);
                    h.remove(HEADER_USER_ROLE);
                    h.remove(HEADER_USER_VERIFIED);
                    h.remove(HEADER_INTERNAL_TOKEN);
                });

        // Explicitly block Eureka dashboard/API and sensitive actuator endpoints through Gateway
        if (isBlockedInfrastructurePath(path)) {
            return errorWriter.write(
                    exchange,
                    HttpStatus.FORBIDDEN,
                    "This infrastructure endpoint is not publicly accessible."
            );
        }

        if (method == HttpMethod.OPTIONS || !path.startsWith("/api/")) {
            return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
        }

        injectInternalToken(reqBuilder);

        // Defense-in-depth Origin check for cookie-authenticated auth endpoints
        if (isCookieCsrfEndpoint(path)) {
            if (!isOriginAllowedIfPresent(exchange)) {
                return errorWriter.write(
                        exchange,
                        HttpStatus.FORBIDDEN,
                        "Cross-origin request rejected."
                );
            }
            return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
        }

        // Block internal-only service endpoints from external callers
        if (isInternalOnlyEndpoint(method, path)) {
            return errorWriter.write(
                    exchange,
                    HttpStatus.FORBIDDEN,
                    "This internal endpoint is not publicly accessible."
            );
        }

        // Public auth endpoints (register/login)
        if (path.startsWith("/api/v1/auth/")) {
            return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        String bearerToken = (authHeader != null && authHeader.startsWith("Bearer "))
                ? authHeader.substring(7).trim()
                : null;
        VerifiedUser user = bearerToken != null ? verifier.verify(bearerToken) : null;

        boolean publicRoute = isPublicRoute(method, path);
        if (publicRoute) {
            // Optional identity propagation on public routes (e.g. AI assistant, recommendations)
            if (user != null) {
                injectUser(reqBuilder, user);
            }
            return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
        }

        if (user == null) {
            return errorWriter.write(
                    exchange,
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required. Please provide a valid access token."
            );
        }

        if (isAdminOnlyRoute(method, path) && !"ADMIN".equalsIgnoreCase(user.role())) {
            return errorWriter.write(
                    exchange,
                    HttpStatus.FORBIDDEN,
                    "Administrator privileges are required for this action."
            );
        }

        injectUser(reqBuilder, user);
        return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
    }

    private void injectInternalToken(ServerHttpRequest.Builder reqBuilder) {
        if (!internalToken.isEmpty()) {
            reqBuilder.headers(h -> h.set(HEADER_INTERNAL_TOKEN, internalToken));
        }
    }

    private boolean isBlockedInfrastructurePath(String path) {
        if (path == null) {
            return false;
        }
        String p = path.toLowerCase();
        return p.equals("/eureka")
                || p.startsWith("/eureka/")
                || p.startsWith("/actuator/prometheus")
                || p.startsWith("/actuator/metrics")
                || p.startsWith("/actuator/env")
                || p.startsWith("/actuator/gateway")
                || p.startsWith("/actuator/flyway");
    }

    private void injectUser(ServerHttpRequest.Builder reqBuilder, VerifiedUser user) {
        reqBuilder.headers(h -> {
            h.set(HEADER_USER_ID, user.userId());
            h.set(HEADER_USER_EMAIL, user.email());
            h.set(HEADER_USER_ROLE, user.role());
            h.set(HEADER_USER_VERIFIED, String.valueOf(user.emailVerified()));
        });
    }

    private boolean isCookieCsrfEndpoint(String path) {
        return "/api/v1/auth/refresh".equals(path) || "/api/v1/auth/logout".equals(path);
    }

    private boolean isOriginAllowedIfPresent(ServerWebExchange exchange) {
        String origin = exchange.getRequest().getHeaders().getFirst(HttpHeaders.ORIGIN);
        if (origin != null && !origin.isBlank()) {
            String normalized = origin.trim().replaceAll("/+$", "").toLowerCase();
            return allowedOrigins.contains(normalized);
        }
        String referer = exchange.getRequest().getHeaders().getFirst(HttpHeaders.REFERER);
        if (referer != null && !referer.isBlank()) {
            try {
                URI uri = URI.create(referer.trim());
                String refOrigin = (uri.getScheme() + "://" + uri.getAuthority()).toLowerCase();
                return allowedOrigins.contains(refOrigin);
            } catch (Exception e) {
                return false;
            }
        }
        // Non-browser clients (curl/Postman) omitting Origin & Referer cannot be CSRF'd by browsers
        return true;
    }

    private boolean isInternalOnlyEndpoint(HttpMethod method, String path) {
        if (path != null && path.startsWith("/api/v1/internal/")) {
            return true;
        }
        return method == HttpMethod.POST
                && ("/api/v1/products/purchase".equals(path)
                    || "/api/v1/products/restore-stock".equals(path)
                    || "/api/v1/coupons/redeem".equals(path)
                    || "/api/v1/bulk-pricing/quote".equals(path)
                    || (path.startsWith("/api/v1/orders/") && path.endsWith("/payment-result")));
    }

    private boolean isPublicRoute(HttpMethod method, String path) {
        if (method == HttpMethod.GET) {
            if ("/api/v1/products/low-stock".equals(path)) {
                return false;
            }
            if ("/api/v1/products".equals(path) || path.startsWith("/api/v1/products/")) {
                return true;
            }
            if ("/api/v1/categories".equals(path) || path.startsWith("/api/v1/categories/")) {
                return true;
            }
            if (path.startsWith("/api/v1/bulk-pricing/product/")) {
                return true;
            }
            if ("/api/v1/ai/recommendations".equals(path)) {
                return true;
            }
            if ("/api/v1/payments/razorpay/config".equals(path)) {
                return true;
            }
        }
        if (method == HttpMethod.POST) {
            if ("/api/v1/ai/search".equals(path) || "/api/v1/ai/assistant".equals(path)) {
                return true;
            }
            if ("/api/v1/payments/razorpay/webhook".equals(path)) {
                return true;
            }
            if ("/api/v1/orders/cod-eligibility".equals(path)) {
                return true;
            }
        }
        return false;
    }

    private boolean isAdminOnlyRoute(HttpMethod method, String path) {
        if (path.startsWith("/api/v1/admin/") || path.startsWith("/api/v1/ai/admin/")) {
            return true;
        }
        if (method == HttpMethod.GET && "/api/v1/products/low-stock".equals(path)) {
            return true;
        }
        // Customer management (except /me and /me/**)
        if ("/api/v1/customers".equals(path)
                || (path.startsWith("/api/v1/customers/") && !path.startsWith("/api/v1/customers/me"))) {
            return true;
        }
        // Product mutations (excluding public GETs and customer reviews)
        if (path.startsWith("/api/v1/products") && !path.contains("/reviews") && method != HttpMethod.GET) {
            return true;
        }
        // Category mutations
        if (path.startsWith("/api/v1/categories") && method != HttpMethod.GET) {
            return true;
        }
        // Bulk pricing CRUD (public preview GET /product/** already permitted above)
        if (path.startsWith("/api/v1/bulk-pricing") && !path.startsWith("/api/v1/bulk-pricing/product/")) {
            return true;
        }
        // Coupon CRUD (except POST /validate)
        if (path.startsWith("/api/v1/coupons") && !"/api/v1/coupons/validate".equals(path)) {
            return true;
        }
        // Returns admin endpoints (list-all GET /api/v1/returns and /admin/**)
        if ((method == HttpMethod.GET && "/api/v1/returns".equals(path))
                || path.startsWith("/api/v1/returns/admin/")) {
            return true;
        }
        // Orders: list all (GET /orders) or status update (PATCH /orders/{id}/status)
        if (method == HttpMethod.GET && "/api/v1/orders".equals(path)) {
            return true;
        }
        if (method == HttpMethod.PATCH && path.startsWith("/api/v1/orders/") && path.endsWith("/status")) {
            return true;
        }
        // Payments: list all, direct POST, or refund
        if (method == HttpMethod.GET && "/api/v1/payments".equals(path)) {
            return true;
        }
        if (method == HttpMethod.POST && ("/api/v1/payments".equals(path) || path.endsWith("/refund"))) {
            return true;
        }
        return false;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}
