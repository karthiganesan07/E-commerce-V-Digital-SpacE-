package in.pandac.ecommerce.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

@Component
@Slf4j
public class GeminiAiProvider implements AiProvider {

    private static final long RATE_LIMIT_COOLDOWN_MS = 60_000L;

    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final String baseUrl;
    private final HttpClient httpClient;
    private final AtomicLong rateLimitedUntilMs = new AtomicLong(0L);

    public GeminiAiProvider(
            ObjectMapper objectMapper,
            @Value("${app.ai.gemini-api-key:${GEMINI_API_KEY:}}") String apiKey,
            @Value("${app.ai.gemini-model:gemini-2.5-flash}") String model,
            @Value("${app.ai.gemini-base-url:https://generativelanguage.googleapis.com}") String baseUrl
    ) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = (model != null && !model.isBlank()) ? model.trim() : "gemini-2.5-flash";
        this.baseUrl = (baseUrl != null && !baseUrl.isBlank())
                ? baseUrl.trim().replaceAll("/+$", "")
                : "https://generativelanguage.googleapis.com";
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    @Override
    public String getMode() {
        return "gemini";
    }

    @Override
    public boolean isAvailable() {
        return !apiKey.isBlank();
    }

    @Override
    public Optional<String> generateText(String systemInstruction, String userPrompt) {
        if (!isAvailable()) {
            return Optional.empty();
        }
        long now = System.currentTimeMillis();
        if (now < rateLimitedUntilMs.get()) {
            log.debug("Gemini API in cooldown after HTTP 429 — using deterministic fallback");
            return Optional.empty();
        }
        try {
            Map<String, Object> payload = Map.of(
                    "systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))),
                    "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt)))),
                    "generationConfig", Map.of(
                            "temperature", 0.3,
                            "maxOutputTokens", 450
                    )
            );
            String jsonBody = objectMapper.writeValueAsString(payload);
            URI uri = URI.create(baseUrl + "/v1beta/models/" + model + ":generateContent");

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .timeout(Duration.ofSeconds(8))
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 429) {
                rateLimitedUntilMs.set(System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS);
                log.warn("Gemini API quota/rate limit (HTTP 429) — backing off 60s and falling back to deterministic provider");
                return Optional.empty();
            }
            if (status == 401 || status == 403) {
                log.warn("Gemini API authentication rejected (HTTP {}) — check GEMINI_API_KEY configuration; falling back to deterministic provider",
                        status);
                return Optional.empty();
            }
            if (status < 200 || status >= 300) {
                log.warn("Gemini API returned non-2xx status={} — falling back to deterministic provider", status);
                return Optional.empty();
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode textNode = root.path("candidates").path(0)
                    .path("content").path("parts").path(0).path("text");
            if (textNode.isMissingNode() || textNode.asText().isBlank()) {
                return Optional.empty();
            }
            return Optional.of(textNode.asText().trim());
        } catch (HttpTimeoutException ex) {
            log.warn("Gemini API request timed out (>8s) — falling back to deterministic provider");
            return Optional.empty();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Gemini API invocation interrupted — falling back to deterministic provider");
            return Optional.empty();
        } catch (Exception ex) {
            log.warn("Gemini API invocation failed ({}) — falling back to deterministic provider",
                    ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
