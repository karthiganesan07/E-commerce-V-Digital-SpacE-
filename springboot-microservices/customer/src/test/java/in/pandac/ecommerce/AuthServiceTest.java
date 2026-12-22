package in.pandac.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.ecommerce.auth.AuthDtos.LoginRequest;
import in.pandac.ecommerce.auth.AuthDtos.RegisterRequest;
import in.pandac.ecommerce.auth.AuthService;
import in.pandac.ecommerce.auth.JwtService;
import in.pandac.ecommerce.auth.RefreshToken;
import in.pandac.ecommerce.auth.RefreshTokenRepository;
import in.pandac.ecommerce.customer.Customer;
import in.pandac.ecommerce.customer.CustomerMapper;
import in.pandac.ecommerce.customer.CustomerRepository;
import in.pandac.ecommerce.customer.Role;
import in.pandac.ecommerce.exception.UnauthorizedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String TEST_SECRET = Base64.getEncoder().encodeToString(new byte[48]);

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private AuthService authService;
    private JwtService jwtService;
    private BCryptPasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder(4);
        jwtService = new JwtService(TEST_SECRET, 900_000, new ObjectMapper());
        authService = new AuthService(customerRepository, refreshTokenRepository, new CustomerMapper(), encoder, jwtService);
        ReflectionTestUtils.setField(authService, "refreshExpirationMs", 604_800_000L);
        ReflectionTestUtils.setField(authService, "cookieSecure", false);
    }

    @Test
    void register_hashesPasswordAndIssuesTokens() {
        when(customerRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setId("c-1");
            return c;
        });

        var session = authService.register(new RegisterRequest("Alice", "Smith", "Alice@Example.com", "StrongPass1!", null));

        var captor = ArgumentCaptor.forClass(Customer.class);
        verify(customerRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("alice@example.com");
        assertThat(captor.getValue().getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(captor.getValue().getPasswordHash()).isNotEqualTo("StrongPass1!");
        assertThat(encoder.matches("StrongPass1!", captor.getValue().getPasswordHash())).isTrue();

        assertThat(session.response().accessToken()).isNotBlank();
        assertThat(session.refreshToken()).isNotBlank();
        var cookie = authService.buildRefreshCookie(session.refreshToken());
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Lax");
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
    }

    @Test
    void register_duplicateEmailThrowsConflict() {
        when(customerRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);
        assertThatThrownBy(() -> authService.register(new RegisterRequest("A", "B", "dup@example.com", "StrongPass1!", null)))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void login_wrongPasswordThrowsUnauthorized() {
        var user = Customer.builder().id("c-1").email("a@b.com").passwordHash(encoder.encode("Correct1!")).role(Role.CUSTOMER).build();
        when(customerRepository.findByEmailIgnoreCase("a@b.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("a@b.com", "WrongPass!")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refresh_reusedRevokedTokenRevokesEntireFamily() {
        var raw = "revoked-raw-token";
        var revoked = RefreshToken.builder()
                .id("rt-1")
                .tokenHash(jwtService.sha256Hex(raw))
                .familyId("fam-99")
                .customerId("c-1")
                .expiresAt(Instant.now().plusSeconds(3600))
                .revoked(true)
                .build();
        var activeSibling = RefreshToken.builder()
                .id("rt-2")
                .familyId("fam-99")
                .customerId("c-1")
                .revoked(false)
                .build();

        when(refreshTokenRepository.findByTokenHash(jwtService.sha256Hex(raw))).thenReturn(Optional.of(revoked));
        when(refreshTokenRepository.findAllByFamilyIdAndRevokedFalse("fam-99")).thenReturn(List.of(activeSibling));

        assertThatThrownBy(() -> authService.refresh(raw))
                .isInstanceOf(UnauthorizedException.class);
        assertThat(activeSibling.isRevoked()).isTrue();
        verify(refreshTokenRepository).saveAll(List.of(activeSibling));
    }
}
