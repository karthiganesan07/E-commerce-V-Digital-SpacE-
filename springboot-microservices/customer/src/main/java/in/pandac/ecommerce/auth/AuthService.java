package in.pandac.ecommerce.auth;

import in.pandac.ecommerce.auth.AuthDtos.AuthResponse;
import in.pandac.ecommerce.auth.AuthDtos.AuthSession;
import in.pandac.ecommerce.auth.AuthDtos.LoginRequest;
import in.pandac.ecommerce.auth.AuthDtos.RegisterRequest;
import in.pandac.ecommerce.customer.Customer;
import in.pandac.ecommerce.customer.CustomerMapper;
import in.pandac.ecommerce.customer.CustomerRepository;
import in.pandac.ecommerce.customer.Role;
import in.pandac.ecommerce.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    public static final String REFRESH_COOKIE_NAME = "deskforge_refresh";
    public static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    private final CustomerRepository customerRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final CustomerMapper customerMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Value("${app.jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs;

    @Value("${app.jwt.cookie-secure:false}")
    private boolean cookieSecure;

    public AuthSession register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (customerRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateKeyException("Email already registered");
        }
        Instant now = Instant.now();
        Customer customer = Customer.builder()
                .firstname(request.firstname().trim())
                .lastname(request.lastname().trim())
                .email(email)
                .address(request.address())
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(Role.CUSTOMER)
                .createdDate(now)
                .lastModifiedDate(now)
                .build();
        Customer saved = customerRepository.save(customer);
        log.info("Registered new customer id={} role={}", saved.getId(), saved.getRole());
        return issueSession(saved, UUID.randomUUID().toString());
    }

    public AuthSession login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        Customer customer = customerRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password."));

        if (customer.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), customer.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password.");
        }
        log.info("User logged in id={} role={}", customer.getId(), customer.getRole());
        return issueSession(customer, UUID.randomUUID().toString());
    }

    public AuthSession refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("Refresh token is missing.");
        }
        String hash = jwtService.sha256Hex(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token."));

        if (existing.isRevoked()) {
            // Reuse detection: revoke entire token family
            revokeFamily(existing.getFamilyId());
            log.warn("Refresh token reuse detected for customerId={} familyId={}; revoked family.",
                    existing.getCustomerId(), existing.getFamilyId());
            throw new UnauthorizedException("Refresh token has been revoked. Please log in again.");
        }
        if (existing.getExpiresAt() == null || existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new UnauthorizedException("Refresh token has expired. Please log in again.");
        }

        Customer customer = customerRepository.findById(existing.getCustomerId())
                .orElseThrow(() -> new UnauthorizedException("Account no longer exists."));

        // Rotate: revoke current token and issue new one inside same family
        existing.setRevoked(true);
        refreshTokenRepository.save(existing);
        return issueSession(customer, existing.getFamilyId());
    }

    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = jwtService.sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> revokeFamily(token.getFamilyId()));
    }

    public ResponseCookie buildRefreshCookie(String rawRefreshToken) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, rawRefreshToken)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ofMillis(refreshExpirationMs))
                .build();
    }

    public ResponseCookie clearRefreshCookie() {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(0)
                .build();
    }

    private AuthSession issueSession(Customer customer, String familyId) {
        String accessToken = jwtService.generateAccessToken(customer);
        String rawRefresh = jwtService.generateOpaqueRefreshToken();
        Instant now = Instant.now();

        RefreshToken entity = RefreshToken.builder()
                .tokenHash(jwtService.sha256Hex(rawRefresh))
                .familyId(familyId)
                .customerId(customer.getId())
                .expiresAt(now.plusMillis(refreshExpirationMs))
                .revoked(false)
                .createdAt(now)
                .build();
        refreshTokenRepository.save(entity);

        AuthResponse response = new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessExpirationSeconds(),
                customerMapper.fromCustomer(customer)
        );
        return new AuthSession(response, rawRefresh);
    }

    private void revokeFamily(String familyId) {
        var active = refreshTokenRepository.findAllByFamilyIdAndRevokedFalse(familyId);
        if (active.isEmpty()) return;
        active.forEach(t -> t.setRevoked(true));
        refreshTokenRepository.saveAll(active);
    }
}
