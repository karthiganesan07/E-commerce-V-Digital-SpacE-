package in.pandac.gateway.filter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RateLimitGlobalFilter implements GlobalFilter, Ordered {

    private static final int MAX_BUCKETS = 10_000;
    private final boolean enabled;
    private final int authPerMinute;
    private final int aiPerMinute;
    private final int generalPerMinute;
    private final GatewayErrorWriter errorWriter;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanupEpochSec = new AtomicLong(0);

    public RateLimitGlobalFilter(
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.auth-per-minute:20}") int authPerMinute,
            @Value("${app.rate-limit.ai-per-minute:30}") int aiPerMinute,
            @Value("${app.rate-limit.general-per-minute:120}") int generalPerMinute,
            GatewayErrorWriter errorWriter
    ) {
        this.enabled = enabled;
        this.authPerMinute = Math.max(1, authPerMinute);
        this.aiPerMinute = Math.max(1, aiPerMinute);
        this.generalPerMinute = Math.max(1, generalPerMinute);
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!enabled || exchange.getRequest().getMethod() == HttpMethod.OPTIONS) {
            return chain.filter(exchange);
        }
        String path = exchange.getRequest().getURI().getPath();
        if (!path.startsWith("/api/")) {
            return chain.filter(exchange);
        }

        cleanupIfNeeded();

        String category;
        int limit;
        if (path.startsWith("/api/v1/auth/")) {
            category = "auth";
            limit = authPerMinute;
        } else if (path.startsWith("/api/v1/ai/")) {
            category = "ai";
            limit = aiPerMinute;
        } else {
            category = "general";
            limit = generalPerMinute;
        }

        String clientKey = resolveClientIp(exchange) + ":" + category;
        long nowMs = System.currentTimeMillis();
        Bucket bucket = buckets.computeIfAbsent(clientKey, k -> new Bucket(limit, nowMs));

        if (!bucket.tryConsume(limit, nowMs)) {
            exchange.getResponse().getHeaders().set("Retry-After", "60");
            return errorWriter.write(
                    exchange,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Rate limit exceeded. Please wait before retrying."
            );
        }
        return chain.filter(exchange);
    }

    private String resolveClientIp(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        if (remote != null && remote.getAddress() != null) {
            return remote.getAddress().getHostAddress();
        }
        return "unknown";
    }

    private void cleanupIfNeeded() {
        long nowSec = Instant.now().getEpochSecond();
        long prev = lastCleanupEpochSec.get();
        if (nowSec - prev < 120 && buckets.size() < MAX_BUCKETS) {
            return;
        }
        if (!lastCleanupEpochSec.compareAndSet(prev, nowSec)) {
            return;
        }
        long staleBeforeMs = System.currentTimeMillis() - 180_000L;
        Iterator<Map.Entry<String, Bucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().lastAccessMs < staleBeforeMs) {
                it.remove();
            }
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    private static final class Bucket {
        private double tokens;
        private long lastRefillMs;
        private volatile long lastAccessMs;

        Bucket(int capacity, long nowMs) {
            this.tokens = capacity;
            this.lastRefillMs = nowMs;
            this.lastAccessMs = nowMs;
        }

        synchronized boolean tryConsume(int capacityPerMinute, long nowMs) {
            double elapsedMin = Math.max(0, (nowMs - lastRefillMs) / 60_000.0);
            if (elapsedMin > 0) {
                tokens = Math.min(capacityPerMinute, tokens + elapsedMin * capacityPerMinute);
                lastRefillMs = nowMs;
            }
            lastAccessMs = nowMs;
            if (tokens >= 1.0) {
                tokens -= 1.0;
                return true;
            }
            return false;
        }
    }
}
