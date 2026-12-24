package in.pandac.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

@Component
public class JwtTokenVerifier {

    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final byte[] secretKey;
    private final ObjectMapper objectMapper;

    public JwtTokenVerifier(
            @Value("${app.jwt.secret}") String base64Secret,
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
        this.objectMapper = objectMapper;
    }

    @SuppressWarnings("unchecked")
    public VerifiedUser verify(String token) {
        if (token == null || token.isBlank()) return null;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return null;

        try {
            // Confirm header alg is HS256 to prevent algorithm-confusion attacks
            Map<String, Object> header = objectMapper.readValue(URL_DECODER.decode(parts[0]), Map.class);
            if (!"HS256".equals(header.get("alg"))) return null;

            String expectedSig = sign(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(
                    expectedSig.getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8)
            )) {
                return null;
            }

            Map<String, Object> claims = objectMapper.readValue(URL_DECODER.decode(parts[1]), Map.class);
            Object expObj = claims.get("exp");
            if (!(expObj instanceof Number expNum) || expNum.longValue() <= Instant.now().getEpochSecond()) {
                return null;
            }
            Object sub = claims.get("sub");
            Object email = claims.get("email");
            Object role = claims.get("role");
            if (sub == null || email == null || role == null) return null;
            boolean emailVerified = !(claims.get("emailVerified") instanceof Boolean b) || b;

            return new VerifiedUser(sub.toString(), email.toString(), role.toString(), emailVerified);
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey, "HmacSHA256"));
            return URL_ENCODER.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to verify JWT signature", e);
        }
    }

    public record VerifiedUser(String userId, String email, String role, boolean emailVerified) {
        public VerifiedUser(String userId, String email, String role) {
            this(userId, email, role, true);
        }
    }
}
