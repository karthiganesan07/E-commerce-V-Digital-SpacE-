package in.pandac.ecommerce.auth;

import in.pandac.ecommerce.auth.AuthDtos.AuthResponse;
import in.pandac.ecommerce.auth.AuthDtos.AuthSession;
import in.pandac.ecommerce.auth.AuthDtos.GenericMessageResponse;
import in.pandac.ecommerce.auth.AuthDtos.LoginRequest;
import in.pandac.ecommerce.auth.AuthDtos.RegisterRequest;
import in.pandac.ecommerce.auth.AuthDtos.ResetPasswordRequest;
import in.pandac.ecommerce.auth.AuthDtos.TokenValidationResponse;
import in.pandac.ecommerce.auth.AuthDtos.VerifyEmailResponse;
import in.pandac.ecommerce.customer.Customer;
import in.pandac.ecommerce.customer.CustomerMapper;
import in.pandac.ecommerce.customer.CustomerRepository;
import in.pandac.ecommerce.customer.Role;
import in.pandac.ecommerce.exception.BadRequestException;
import in.pandac.ecommerce.exception.TooManyRequestsException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class AuthService {

    public static final String REFRESH_COOKIE_NAME = "deskforge_refresh";
    public static final String REFRESH_COOKIE_PATH = "/api/v1/auth";
    private static final String GENERIC_RESET_MSG =
            "If an account exists for this email address, password reset instructions have been sent.";
    private static final String GENERIC_VERIFY_RESEND_MSG =
            "If the account is eligible for verification, a verification link has been sent.";

    private final CustomerRepository customerRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final CustomerMapper customerMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final AuthEmailProducer authEmailProducer;

    @Value("${app.jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs = 604_800_000L;

    @Value("${app.jwt.cookie-secure:false}")
    private boolean cookieSecure = false;

    @Value("${app.auth.reset-token-expiration-ms:900000}")
    private long resetTokenExpirationMs = 900_000L;

    @Value("${app.auth.verification-token-expiration-ms:86400000}")
    private long verificationTokenExpirationMs = 86_400_000L;

    @Value("${app.auth.email-cooldown-seconds:60}")
    private long emailCooldownSeconds = 60L;

    @Value("${app.auth.require-email-verification:true}")
    private boolean requireEmailVerification = true;

    @Value("${app.frontend.base-url:http://localhost:5174}")
    private String frontendBaseUrl = "http://localhost:5174";

    public AuthService(
            CustomerRepository customerRepository,
            RefreshTokenRepository refreshTokenRepository,
            CustomerMapper customerMapper,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this(customerRepository, refreshTokenRepository, customerMapper, passwordEncoder, jwtService,
                null, null, null);
    }

    @Autowired
    public AuthService(
            CustomerRepository customerRepository,
            RefreshTokenRepository refreshTokenRepository,
            CustomerMapper customerMapper,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            AuthEmailProducer authEmailProducer
    ) {
        this.customerRepository = customerRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.customerMapper = customerMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.authEmailProducer = authEmailProducer;
    }

    public AuthSession register(RegisterRequest request) {
        String pwErr = PasswordPolicy.validateMessage(request.password());
        if (pwErr != null) {
            throw new BadRequestException(pwErr);
        }
        String email = request.email().trim().toLowerCase();
        if (customerRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateKeyException("Email already registered");
        }
        Instant now = Instant.now();
        boolean verifiedOnCreate = !requireEmailVerification;
        Customer customer = Customer.builder()
                .firstname(request.firstname().trim())
                .lastname(request.lastname().trim())
                .email(email)
                .address(request.address())
                .addresses(CustomerMapper.hasAnyAddressField(request.address())
                        ? customerMapper.toCustomer(new in.pandac.ecommerce.customer.CustomerRequest(
                                null, request.firstname(), request.lastname(), email, request.address()))
                                .getAddresses()
                        : List.of())
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(Role.CUSTOMER)
                .emailVerified(verifiedOnCreate)
                .emailVerifiedAt(verifiedOnCreate ? now : null)
                .createdDate(now)
                .lastModifiedDate(now)
                .build();
        Customer saved = customerRepository.save(customer);
        log.info("Registered new customer id={} role={} emailVerified={}",
                saved.getId(), saved.getRole(), saved.isEffectivelyEmailVerified());

        if (!verifiedOnCreate) {
            issueVerificationTokenAndPublish(saved);
        }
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

    public GenericMessageResponse forgotPassword(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank() || passwordResetTokenRepository == null) {
            return new GenericMessageResponse(GENERIC_RESET_MSG);
        }
        String email = rawEmail.trim().toLowerCase();
        Optional<Customer> customerOpt = customerRepository.findByEmailIgnoreCase(email);
        if (customerOpt.isEmpty()) {
            // Enumerate-safe generic success even for unknown emails
            return new GenericMessageResponse(GENERIC_RESET_MSG);
        }
        Customer customer = customerOpt.get();
        Instant now = Instant.now();

        Optional<PasswordResetToken> latest =
                passwordResetTokenRepository.findFirstByEmailIgnoreCaseOrderByCreatedAtDesc(email);
        if (latest.isPresent() && latest.get().getCreatedAt() != null
                && latest.get().getCreatedAt().plusSeconds(Math.max(10, emailCooldownSeconds)).isAfter(now)) {
            log.info("Password reset request throttled silently within cooldown customerId={}", customer.getId());
            return new GenericMessageResponse(GENERIC_RESET_MSG);
        }

        List<PasswordResetToken> activeTokens =
                passwordResetTokenRepository.findAllByCustomerIdAndUsedFalse(customer.getId());
        if (!activeTokens.isEmpty()) {
            activeTokens.forEach(t -> {
                t.setUsed(true);
                t.setUsedAt(now);
            });
            passwordResetTokenRepository.saveAll(activeTokens);
        }

        String rawToken = jwtService.generateSecureActionToken();
        PasswordResetToken saved = passwordResetTokenRepository.save(PasswordResetToken.builder()
                .tokenHash(jwtService.sha256Hex(rawToken))
                .customerId(customer.getId())
                .email(customer.getEmail())
                .expiresAt(now.plusMillis(Math.max(60_000L, resetTokenExpirationMs)))
                .used(false)
                .createdAt(now)
                .build());

        publishAuthEmailSafely(
                "PASSWORD_RESET",
                customer,
                buildFrontendActionUrl("/reset-password", rawToken),
                (int) Math.max(1, Math.round(resetTokenExpirationMs / 60_000.0)),
                saved.getId()
        );
        return new GenericMessageResponse(GENERIC_RESET_MSG);
    }

    public TokenValidationResponse validateResetToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || passwordResetTokenRepository == null) {
            return new TokenValidationResponse(false, "Password reset token is missing or invalid.");
        }
        String hash = jwtService.sha256Hex(rawToken.trim());
        Optional<PasswordResetToken> opt = passwordResetTokenRepository.findByTokenHash(hash);
        if (opt.isEmpty()) {
            return new TokenValidationResponse(false, "This password reset link is invalid or has already been used.");
        }
        PasswordResetToken token = opt.get();
        if (token.isUsed() || token.getExpiresAt() == null || !token.getExpiresAt().isAfter(Instant.now())) {
            return new TokenValidationResponse(false, "This password reset link has expired or already been used.");
        }
        return new TokenValidationResponse(true, "Reset link verified. You may set a new password.");
    }

    public GenericMessageResponse resetPassword(ResetPasswordRequest request) {
        if (request == null || request.token() == null || request.token().isBlank() || passwordResetTokenRepository == null) {
            throw new BadRequestException("Invalid password reset token.");
        }
        String pwErr = PasswordPolicy.validateMessage(request.newPassword());
        if (pwErr != null) {
            throw new BadRequestException(pwErr);
        }

        String hash = jwtService.sha256Hex(request.token().trim());
        PasswordResetToken token = passwordResetTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset link."));

        Instant now = Instant.now();
        if (token.isUsed() || token.getExpiresAt() == null || !token.getExpiresAt().isAfter(now)) {
            throw new BadRequestException("This password reset link has expired or already been used.");
        }

        Customer customer = customerRepository.findById(token.getCustomerId())
                .orElseThrow(() -> new BadRequestException("Account is no longer available."));

        customer.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        customer.setLastModifiedDate(now);
        customerRepository.save(customer);

        token.setUsed(true);
        token.setUsedAt(now);
        passwordResetTokenRepository.save(token);

        // Invalidate any other active reset tokens for this customer
        List<PasswordResetToken> remaining = passwordResetTokenRepository.findAllByCustomerIdAndUsedFalse(customer.getId());
        if (!remaining.isEmpty()) {
            remaining.forEach(t -> {
                t.setUsed(true);
                t.setUsedAt(now);
            });
            passwordResetTokenRepository.saveAll(remaining);
        }

        // Revoke all refresh tokens/sessions across devices after password change
        revokeAllUserRefreshTokens(customer.getId());
        log.info("Password reset completed and active sessions revoked for customerId={}", customer.getId());
        return new GenericMessageResponse("Your password has been reset successfully. Please sign in with your new password.");
    }

    public VerifyEmailResponse verifyEmail(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || emailVerificationTokenRepository == null) {
            throw new BadRequestException("Verification token is missing or invalid.");
        }
        String hash = jwtService.sha256Hex(rawToken.trim());
        EmailVerificationToken token = emailVerificationTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BadRequestException("Invalid or expired verification link."));

        Instant now = Instant.now();
        if (token.isUsed()) {
            throw new BadRequestException("This email verification link has already been used.");
        }
        if (token.getExpiresAt() == null || !token.getExpiresAt().isAfter(now)) {
            throw new BadRequestException("This email verification link has expired. Request a new verification link.");
        }

        Customer customer = customerRepository.findById(token.getCustomerId())
                .orElseThrow(() -> new BadRequestException("Account is no longer available."));
        customer.setEmailVerified(Boolean.TRUE);
        if (customer.getEmailVerifiedAt() == null) {
            customer.setEmailVerifiedAt(now);
        }
        customer.setLastModifiedDate(now);
        Customer saved = customerRepository.save(customer);

        token.setUsed(true);
        token.setUsedAt(now);
        emailVerificationTokenRepository.save(token);

        List<EmailVerificationToken> remaining = emailVerificationTokenRepository.findAllByCustomerIdAndUsedFalse(customer.getId());
        if (!remaining.isEmpty()) {
            remaining.forEach(t -> {
                t.setUsed(true);
                t.setUsedAt(now);
            });
            emailVerificationTokenRepository.saveAll(remaining);
        }

        log.info("Verified email for customerId={}", saved.getId());
        return new VerifyEmailResponse(
                "Email address verified cleanly! Checkout and account features are unlocked.",
                true,
                customerMapper.fromCustomer(saved)
        );
    }

    public GenericMessageResponse resendVerification(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank() || emailVerificationTokenRepository == null) {
            return new GenericMessageResponse(GENERIC_VERIFY_RESEND_MSG);
        }
        String email = rawEmail.trim().toLowerCase();
        Optional<Customer> opt = customerRepository.findByEmailIgnoreCase(email);
        if (opt.isEmpty() || opt.get().isEffectivelyEmailVerified()) {
            return new GenericMessageResponse(GENERIC_VERIFY_RESEND_MSG);
        }

        Customer customer = opt.get();
        Instant now = Instant.now();
        Optional<EmailVerificationToken> latest =
                emailVerificationTokenRepository.findFirstByEmailIgnoreCaseOrderByCreatedAtDesc(email);
        if (latest.isPresent() && latest.get().getCreatedAt() != null
                && latest.get().getCreatedAt().plusSeconds(Math.max(10, emailCooldownSeconds)).isAfter(now)) {
            throw new TooManyRequestsException(
                    "Please wait " + emailCooldownSeconds + " seconds before requesting another verification email."
            );
        }

        issueVerificationTokenAndPublish(customer);
        return new GenericMessageResponse(GENERIC_VERIFY_RESEND_MSG);
    }

    public GenericMessageResponse resendVerificationForAuthenticatedUser(String customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new UnauthorizedException("Account not found."));
        if (customer.isEffectivelyEmailVerified()) {
            return new GenericMessageResponse("Your email address is already verified.");
        }
        return resendVerification(customer.getEmail());
    }

    private void issueVerificationTokenAndPublish(Customer customer) {
        if (emailVerificationTokenRepository == null) {
            return;
        }
        Instant now = Instant.now();
        List<EmailVerificationToken> existing = emailVerificationTokenRepository.findAllByCustomerIdAndUsedFalse(customer.getId());
        if (!existing.isEmpty()) {
            existing.forEach(t -> {
                t.setUsed(true);
                t.setUsedAt(now);
            });
            emailVerificationTokenRepository.saveAll(existing);
        }

        String rawToken = jwtService.generateSecureActionToken();
        EmailVerificationToken saved = emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                .tokenHash(jwtService.sha256Hex(rawToken))
                .customerId(customer.getId())
                .email(customer.getEmail())
                .expiresAt(now.plusMillis(Math.max(60_000L, verificationTokenExpirationMs)))
                .used(false)
                .createdAt(now)
                .build());

        publishAuthEmailSafely(
                "EMAIL_VERIFICATION",
                customer,
                buildFrontendActionUrl("/verify-email", rawToken),
                (int) Math.max(1, Math.round(verificationTokenExpirationMs / 60_000.0)),
                saved.getId()
        );
    }

    private void publishAuthEmailSafely(
            String eventType,
            Customer customer,
            String actionUrl,
            int expiresMinutes,
            String eventId
    ) {
        if (authEmailProducer == null) {
            return;
        }
        try {
            String fullName = ((customer.getFirstname() != null ? customer.getFirstname() : "")
                    + " " + (customer.getLastname() != null ? customer.getLastname() : "")).trim();
            authEmailProducer.sendAuthEmail(new AuthEmailEvent(
                    eventId != null ? eventId : UUID.randomUUID().toString(),
                    eventType,
                    customer.getId(),
                    customer.getEmail(),
                    fullName.isEmpty() ? "Customer" : fullName,
                    actionUrl,
                    expiresMinutes,
                    Instant.now()
            ));
        } catch (Exception ex) {
            log.warn("Failed to enqueue {} notification event for customerId={}: {}",
                    eventType, customer.getId(), ex.getClass().getSimpleName());
        }
    }

    private String buildFrontendActionUrl(String path, String rawToken) {
        String base = (frontendBaseUrl != null && !frontendBaseUrl.isBlank())
                ? frontendBaseUrl.trim().replaceAll("/+$", "")
                : "http://localhost:5174";
        return base + path + "?token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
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

    private void revokeAllUserRefreshTokens(String customerId) {
        var active = refreshTokenRepository.findAllByCustomerIdAndRevokedFalse(customerId);
        if (active.isEmpty()) return;
        active.forEach(t -> t.setRevoked(true));
        refreshTokenRepository.saveAll(active);
    }
}
