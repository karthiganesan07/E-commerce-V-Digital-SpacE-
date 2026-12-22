package in.pandac.ecommerce.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;

/**
 * Rejects direct HTTP access to this downstream microservice unless the request carries
 * the shared internal service token injected by the API Gateway or trusted inter-service callers.
 * Leaves /actuator/health and /actuator/info reachable for local probes.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class InternalServiceAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Internal-Service-Token";

    private final byte[] expectedTokenBytes;

    public InternalServiceAuthFilter(
            @Value("${app.security.internal-token:}") String expectedToken
    ) {
        String trimmed = expectedToken != null ? expectedToken.trim() : "";
        this.expectedTokenBytes = trimmed.isEmpty() ? null : trimmed.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (expectedTokenBytes == null) {
            return true;
        }
        String path = request.getRequestURI();
        return "/actuator/health".equals(path)
                || path.startsWith("/actuator/health/")
                || "/actuator/info".equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        byte[] providedBytes = provided != null ? provided.trim().getBytes(StandardCharsets.UTF_8) : new byte[0];
        if (!MessageDigest.isEqual(expectedTokenBytes, providedBytes)) {
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            String path = request.getRequestURI() != null ? request.getRequestURI().replace("\"", "") : "";
            String corr = correlationId != null ? correlationId.replace("\"", "") : "";
            response.getWriter().write(
                    "{\"timestamp\":\"" + Instant.now()
                            + "\",\"status\":401,\"error\":\"Unauthorized\""
                            + ",\"message\":\"Direct service access denied. Route requests through the API Gateway.\""
                            + ",\"path\":\"" + path + "\""
                            + ",\"correlationId\":\"" + corr + "\"}"
            );
            return;
        }
        filterChain.doFilter(request, response);
    }
}
