package in.pandac.ecommerce.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.ecommerce.customer.Customer;
import in.pandac.ecommerce.customer.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class JwtService {

    private static final String HEADER_JSON = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final byte[] secretKey;
    private final long accessExpirationMs;
    private final ObjectMapper objectMapper;

    public JwtService(
            @Value("${app.jwt.secret}") String base64Secret,
            @Value("${app.jwt.access-expiration-ms:900000}") long accessExpirationMs,
            ObjectMapper objectMapper
    ) {
        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET environment variable must be configured.");
        }
        byte[] decoded = Base64.getDecoder().decode(base64Secret.trim());
        if (decoded.length < 32) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes (256 bits).");
        }
        this.secretKey = decoded;
        this.accessExpirationMs = accessExpirationMs;
        this.objectMapper = objectMapper;
    }

    public String generateAccessToken(Customer customer) {
        long nowSec = Instant.now().getEpochSecond();
        long expSec = nowSec + Math.max(60, accessExpirationMs / 1000L);
        Role role = customer.getRole() != null ? customer.getRole() : Role.CUSTOMER;

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", customer.getId());
        claims.put("email", customer.getEmail());
        claims.put("role", role.name());
        claims.put("emailVerified", customer.isEffectivelyEmailVerified());
        claims.put("iat", nowSec);
        claims.put("exp", expSec);

        try {
            String header = URL_ENCODER.encodeToString(HEADER_JSON.getBytes(StandardCharsets.UTF_8));
            String payload = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(claims));
            String signingInput = header + "." + payload;
            String signature = sign(signingInput);
            return signingInput + "." + signature;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate JWT access token", e);
        }
    }

    public long getAccessExpirationSeconds() {
        return Math.max(60, accessExpirationMs / 1000L);
    }

    public String generateOpaqueRefreshToken() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return URL_ENCODER.encodeToString(bytes);
    }

    public String generateSecureActionToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return URL_ENCODER.encodeToString(bytes);
    }

    public String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public boolean verifySignature(String token) {
        if (token == null) return false;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return false;
        String expected = sign(parts[0] + "." + parts[1]);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8)
        );
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> parseClaimsIfValid(String token) {
        if (!verifySignature(token)) return null;
        try {
            String[] parts = token.split("\\.");
            byte[] payloadBytes = URL_DECODER.decode(parts[1]);
            Map<String, Object> claims = objectMapper.readValue(payloadBytes, Map.class);
            Object expObj = claims.get("exp");
            if (!(expObj instanceof Number expNum)) return null;
            if (expNum.longValue() <= Instant.now().getEpochSecond()) return null;
            return claims;
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey, "HmacSHA256"));
            byte[] sig = mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
            return URL_ENCODER.encodeToString(sig);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign JWT", e);
        }
    }
}
