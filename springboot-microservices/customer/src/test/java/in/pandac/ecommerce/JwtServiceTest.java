package in.pandac.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.ecommerce.auth.JwtService;
import in.pandac.ecommerce.customer.Customer;
import in.pandac.ecommerce.customer.Role;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = Base64.getEncoder().encodeToString(new byte[48]);

    @Test
    void generateAndVerifyValidAccessToken() {
        var jwt = new JwtService(TEST_SECRET, 900_000, new ObjectMapper());
        var user = Customer.builder()
                .id("u-1")
                .email("alice@example.com")
                .role(Role.CUSTOMER)
                .build();

        String token = jwt.generateAccessToken(user);
        var claims = jwt.parseClaimsIfValid(token);

        assertThat(claims).isNotNull();
        assertThat(claims.get("sub")).isEqualTo("u-1");
        assertThat(claims.get("email")).isEqualTo("alice@example.com");
        assertThat(claims.get("role")).isEqualTo("CUSTOMER");
    }

    @Test
    void tamperedToken_isRejected() {
        var jwt = new JwtService(TEST_SECRET, 900_000, new ObjectMapper());
        var user = Customer.builder().id("u-1").email("a@b.com").role(Role.CUSTOMER).build();
        String token = jwt.generateAccessToken(user);
        String tampered = token.substring(0, token.length() - 2) + "XX";

        assertThat(jwt.parseClaimsIfValid(tampered)).isNull();
    }

    @Test
    void shortSecret_throwsException() {
        String shortSecret = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> new JwtService(shortSecret, 900_000, new ObjectMapper()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void expiredAccessToken_isRejected() throws Exception {
        var jwt = new JwtService(TEST_SECRET, 900_000, new ObjectMapper());
        var enc = Base64.getUrlEncoder().withoutPadding();
        String header = enc.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        long pastExp = java.time.Instant.now().getEpochSecond() - 120;
        String payload = enc.encodeToString(("{\"sub\":\"u-1\",\"email\":\"a@b.com\",\"role\":\"CUSTOMER\",\"exp\":" + pastExp + "}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(Base64.getDecoder().decode(TEST_SECRET), "HmacSHA256"));
        String sig = enc.encodeToString(mac.doFinal((header + "." + payload).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        String expired = header + "." + payload + "." + sig;

        assertThat(jwt.parseClaimsIfValid(expired)).isNull();
    }
}
