package in.pandac.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import in.pandac.ecommerce.ai.GeminiAiProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiAiProviderConfigTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void emptyKey_isUnavailableAndSkipsNetworkCalls() {
        GeminiAiProvider provider = new GeminiAiProvider(new ObjectMapper(), "", "gemini-2.0-flash", "http://127.0.0.1:9");
        assertThat(provider.isAvailable()).isFalse();
        assertThat(provider.generateText("sys", "hi")).isEmpty();
    }

    @Test
    void configuredKey_sendsKeyInHeaderNotUrlQueryString() throws Exception {
        AtomicReference<String> capturedQuery = new AtomicReference<>();
        AtomicReference<String> capturedHeader = new AtomicReference<>();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-2.0-flash:generateContent", exchange -> {
            capturedQuery.set(exchange.getRequestURI().getQuery());
            capturedHeader.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            byte[] body = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Ground-truth studio answer.\"}]}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();

        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        GeminiAiProvider provider = new GeminiAiProvider(new ObjectMapper(), "dummy_gemini_key", "gemini-2.0-flash", baseUrl);

        assertThat(provider.isAvailable()).isTrue();
        Optional<String> out = provider.generateText("sys", "prompt");
        assertThat(out).contains("Ground-truth studio answer.");
        assertThat(capturedQuery.get()).isNull();
        assertThat(capturedHeader.get()).isEqualTo("dummy_gemini_key");
    }

    @Test
    void quotaExceeded429_triggersCooldownAndFallsBackGracefully() throws Exception {
        AtomicInteger callCount = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-2.0-flash:generateContent", exchange -> {
            callCount.incrementAndGet();
            exchange.sendResponseHeaders(429, -1);
            exchange.close();
        });
        server.start();

        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        GeminiAiProvider provider = new GeminiAiProvider(new ObjectMapper(), "dummy_gemini_key", "gemini-2.0-flash", baseUrl);

        assertThat(provider.generateText("sys", "prompt1")).isEmpty();
        assertThat(provider.generateText("sys", "prompt2")).isEmpty();
        assertThat(callCount.get()).isEqualTo(1);
    }
}
