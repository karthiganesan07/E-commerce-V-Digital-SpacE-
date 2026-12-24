package in.pandac.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.pandac.ecommerce.audit.AuditLogService;
import in.pandac.ecommerce.auth.AuthController;
import in.pandac.ecommerce.auth.AuthDtos.LoginRequest;
import in.pandac.ecommerce.auth.AuthDtos.RegisterRequest;
import in.pandac.ecommerce.auth.AuthDtos.ResetPasswordRequest;
import in.pandac.ecommerce.auth.AuthEmailEvent;
import in.pandac.ecommerce.auth.AuthEmailProducer;
import in.pandac.ecommerce.auth.AuthService;
import in.pandac.ecommerce.auth.EmailVerificationToken;
import in.pandac.ecommerce.auth.EmailVerificationTokenRepository;
import in.pandac.ecommerce.auth.JwtService;
import in.pandac.ecommerce.auth.PasswordResetToken;
import in.pandac.ecommerce.auth.PasswordResetTokenRepository;
import in.pandac.ecommerce.auth.RefreshToken;
import in.pandac.ecommerce.auth.RefreshTokenRepository;
import in.pandac.ecommerce.customer.Address;
import in.pandac.ecommerce.customer.Customer;
import in.pandac.ecommerce.customer.CustomerAddressController;
import in.pandac.ecommerce.customer.CustomerMapper;
import in.pandac.ecommerce.customer.CustomerPhaseBMigrationRunner;
import in.pandac.ecommerce.customer.CustomerRepository;
import in.pandac.ecommerce.customer.CustomerService;
import in.pandac.ecommerce.customer.Role;
import in.pandac.ecommerce.customer.SavedAddress;
import in.pandac.ecommerce.customer.SavedAddressRequest;
import in.pandac.ecommerce.exception.BadRequestException;
import in.pandac.ecommerce.exception.CustomerNotFoundException;
import in.pandac.ecommerce.exception.TooManyRequestsException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CustomerPhaseBAuthAndAddressTest {

    private static final String TEST_SECRET = Base64.getEncoder().encodeToString(new byte[48]);

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock
    private EmailVerificationTokenRepository emailVerificationTokenRepository;
    @Mock
    private AuthEmailProducer authEmailProducer;
    @Mock
    private AuditLogService auditLogService;

    private BCryptPasswordEncoder encoder;
    private JwtService jwtService;
    private AuthService authService;
    private CustomerService customerService;

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder(4);
        jwtService = new JwtService(TEST_SECRET, 900_000, new ObjectMapper());
        CustomerMapper mapper = new CustomerMapper();
        authService = new AuthService(
                customerRepository,
                refreshTokenRepository,
                mapper,
                encoder,
                jwtService,
                passwordResetTokenRepository,
                emailVerificationTokenRepository,
                authEmailProducer
        );
        ReflectionTestUtils.setField(authService, "requireEmailVerification", true);
        ReflectionTestUtils.setField(authService, "emailCooldownSeconds", 60L);
        ReflectionTestUtils.setField(authService, "resetTokenExpirationMs", 900_000L);
        ReflectionTestUtils.setField(authService, "verificationTokenExpirationMs", 86_400_000L);

        customerService = new CustomerService(customerRepository, mapper);
    }

    @Test
    void forgotPassword_unknownEmailReturnsGenericOkWithoutPublishing() {
        when(customerRepository.findByEmailIgnoreCase("unknown@example.com")).thenReturn(Optional.empty());
        var resp = authService.forgotPassword("unknown@example.com");
        assertThat(resp.message()).contains("If an account exists");
        verify(authEmailProducer, never()).sendAuthEmail(any());
    }

    @Test
    void forgotPassword_knownCustomerStoresHashedTokenAndPublishesResetLink() {
        var customer = Customer.builder()
                .id("c-10")
                .firstname("Meera")
                .lastname("Nair")
                .email("meera@example.com")
                .role(Role.CUSTOMER)
                .build();
        when(customerRepository.findByEmailIgnoreCase("meera@example.com")).thenReturn(Optional.of(customer));
        when(passwordResetTokenRepository.findFirstByEmailIgnoreCaseOrderByCreatedAtDesc("meera@example.com"))
                .thenReturn(Optional.empty());
        when(passwordResetTokenRepository.findAllByCustomerIdAndUsedFalse("c-10")).thenReturn(List.of());
        when(passwordResetTokenRepository.save(any())).thenAnswer(inv -> {
            PasswordResetToken t = inv.getArgument(0);
            t.setId("prt-1");
            return t;
        });

        var resp = authService.forgotPassword("Meera@Example.com");
        assertThat(resp.message()).contains("If an account exists");

        var eventCaptor = ArgumentCaptor.forClass(AuthEmailEvent.class);
        verify(authEmailProducer).sendAuthEmail(eventCaptor.capture());
        AuthEmailEvent event = eventCaptor.getValue();
        assertThat(event.eventType()).isEqualTo("PASSWORD_RESET");
        assertThat(event.actionUrl()).contains("/reset-password?token=");

        String rawToken = event.actionUrl().substring(event.actionUrl().indexOf("token=") + 6);
        var savedCaptor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getTokenHash()).isEqualTo(jwtService.sha256Hex(rawToken));
        assertThat(savedCaptor.getValue().getTokenHash()).isNotEqualTo(rawToken);
    }

    @Test
    void resetPassword_updatesPasswordRevokesRefreshTokensAndBlocksReuse() {
        String raw = "raw-reset-token-12345";
        String hash = jwtService.sha256Hex(raw);
        var token = PasswordResetToken.builder()
                .id("prt-1")
                .tokenHash(hash)
                .customerId("c-10")
                .email("meera@example.com")
                .expiresAt(Instant.now().plusSeconds(600))
                .used(false)
                .build();
        var customer = Customer.builder()
                .id("c-10")
                .firstname("Meera")
                .lastname("Nair")
                .email("meera@example.com")
                .passwordHash(encoder.encode("OldPass123"))
                .role(Role.CUSTOMER)
                .emailVerified(true)
                .build();
        var activeRt = RefreshToken.builder().id("rt-1").customerId("c-10").revoked(false).build();

        when(passwordResetTokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(token));
        when(customerRepository.findById("c-10")).thenReturn(Optional.of(customer));
        when(passwordResetTokenRepository.findAllByCustomerIdAndUsedFalse("c-10")).thenReturn(List.of());
        when(refreshTokenRepository.findAllByCustomerIdAndRevokedFalse("c-10")).thenReturn(List.of(activeRt));

        // Weak password must be rejected
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest(raw, "weakpass")))
                .isInstanceOf(BadRequestException.class);

        var res = authService.resetPassword(new ResetPasswordRequest(raw, "NewStrong99!"));
        assertThat(res.message()).contains("reset successfully");
        assertThat(token.isUsed()).isTrue();
        assertThat(activeRt.isRevoked()).isTrue();

        // Login works with new password & rejects old password
        when(customerRepository.findByEmailIgnoreCase("meera@example.com")).thenReturn(Optional.of(customer));
        assertThat(authService.login(new LoginRequest("meera@example.com", "NewStrong99!")).response().accessToken())
                .isNotBlank();
        assertThatThrownBy(() -> authService.login(new LoginRequest("meera@example.com", "OldPass123")))
                .isInstanceOf(UnauthorizedException.class);

        // Reuse attempt rejected
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest(raw, "Another99!")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void resetPassword_expiredTokenRejected() {
        String raw = "expired-raw-token";
        String hash = jwtService.sha256Hex(raw);
        var expired = PasswordResetToken.builder()
                .tokenHash(hash)
                .customerId("c-1")
                .expiresAt(Instant.now().minusSeconds(30))
                .used(false)
                .build();
        when(passwordResetTokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(expired));

        assertThat(authService.validateResetToken(raw).valid()).isFalse();
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest(raw, "ValidPass9!")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void registrationAndEmailVerificationLifecycle() {
        when(customerRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            if (c.getId() == null) c.setId("c-new");
            return c;
        });
        when(emailVerificationTokenRepository.findAllByCustomerIdAndUsedFalse("c-new")).thenReturn(List.of());
        when(emailVerificationTokenRepository.save(any())).thenAnswer(inv -> {
            EmailVerificationToken t = inv.getArgument(0);
            t.setId("evt-1");
            return t;
        });

        var session = authService.register(new RegisterRequest("Arjun", "Rao", "new@example.com", "StrongPass1!", null));
        assertThat(session.response().user().emailVerified()).isFalse();

        var evCaptor = ArgumentCaptor.forClass(AuthEmailEvent.class);
        verify(authEmailProducer).sendAuthEmail(evCaptor.capture());
        AuthEmailEvent event = evCaptor.getValue();
        assertThat(event.eventType()).isEqualTo("EMAIL_VERIFICATION");
        String rawVerify = event.actionUrl().substring(event.actionUrl().indexOf("token=") + 6);

        var savedTok = ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(emailVerificationTokenRepository).save(savedTok.capture());

        Customer createdUser = Customer.builder()
                .id("c-new")
                .firstname("Arjun")
                .lastname("Rao")
                .email("new@example.com")
                .role(Role.CUSTOMER)
                .emailVerified(false)
                .build();
        when(emailVerificationTokenRepository.findByTokenHash(jwtService.sha256Hex(rawVerify)))
                .thenReturn(Optional.of(savedTok.getValue()));
        when(customerRepository.findById("c-new")).thenReturn(Optional.of(createdUser));

        var verifyRes = authService.verifyEmail(rawVerify);
        assertThat(verifyRes.verified()).isTrue();
        assertThat(verifyRes.user().emailVerified()).isTrue();
        assertThat(savedTok.getValue().isUsed()).isTrue();

        // Resend throttling test
        createdUser.setEmailVerified(false);
        when(customerRepository.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.of(createdUser));
        when(emailVerificationTokenRepository.findFirstByEmailIgnoreCaseOrderByCreatedAtDesc("new@example.com"))
                .thenReturn(Optional.of(EmailVerificationToken.builder().createdAt(Instant.now()).build()));
        assertThatThrownBy(() -> authService.resendVerification("new@example.com"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void multipleAddresses_crudDefaultUniquenessAndLegacyBackfill() {
        Customer customer = Customer.builder()
                .id("c-addr")
                .firstname("Priya")
                .lastname("Menon")
                .email("priya@example.com")
                .address(Address.builder().street("Legacy MG Road").houseNumber("12A").zipCode("560001").build())
                .addresses(new ArrayList<>())
                .emailVerified(null)
                .role(Role.CUSTOMER)
                .build();
        when(customerRepository.findAll()).thenReturn(List.of(customer));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

        // Non-destructive startup migration keeps legacy user verified & promotes single address to list[0]
        new CustomerPhaseBMigrationRunner(customerRepository).run(new DefaultApplicationArguments());
        assertThat(customer.getEmailVerified()).isTrue();
        assertThat(customer.isEffectivelyEmailVerified()).isTrue();
        assertThat(customer.getAddresses()).hasSize(1);
        assertThat(customer.getAddresses().get(0).isDefault()).isTrue();

        when(customerRepository.findById("c-addr")).thenReturn(Optional.of(customer));
        String legacyId = customer.getAddresses().get(0).getId();

        // Adding a new default clears previous default
        var afterAdd = customerService.addSavedAddress("c-addr", new SavedAddressRequest(
                "WORK", "Priya Menon", "9876543210", "Tech Park Phase 2", "Tower B",
                "402", "Bengaluru", "Karnataka", "29", "560100", "India", true
        ));
        assertThat(afterAdd).hasSize(2);
        assertThat(afterAdd.stream().filter(SavedAddress::isDefault).count()).isEqualTo(1);
        assertThat(customer.getAddress().getZipCode()).isEqualTo("560100");

        // Deleting default promotes remaining legacy address cleanly
        String workId = afterAdd.stream().filter(SavedAddress::isDefault).findFirst().orElseThrow().getId();
        var afterDelete = customerService.deleteSavedAddress("c-addr", workId);
        assertThat(afterDelete).hasSize(1);
        assertThat(afterDelete.get(0).getId()).isEqualTo(legacyId);
        assertThat(afterDelete.get(0).isDefault()).isTrue();
        assertThat(customer.getAddress().getZipCode()).isEqualTo("560001");

        // Customer isolation: cannot modify another user's address
        Customer other = Customer.builder().id("c-other").addresses(new ArrayList<>()).build();
        when(customerRepository.findById("c-other")).thenReturn(Optional.of(other));
        assertThatThrownBy(() -> customerService.deleteSavedAddress("c-other", legacyId))
                .isInstanceOf(CustomerNotFoundException.class);
    }

    @Test
    void mockMvc_addressValidationAndAuthEndpoints() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                        new AuthController(authService),
                        new CustomerAddressController(customerService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        // Unauthenticated address access rejected 401
        mvc.perform(get("/api/v1/customers/me/addresses"))
                .andExpect(status().isUnauthorized());

        // Invalid PIN / state code rejected 400 with fieldErrors
        mvc.perform(post("/api/v1/customers/me/addresses")
                        .header("X-User-Id", "c-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "label": "HOME",
                                  "recipientName": "Priya",
                                  "phone": "12345",
                                  "street": "Main St",
                                  "city": "Chennai",
                                  "state": "Tamil Nadu",
                                  "stateCode": "99",
                                  "zipCode": "000111"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.phone").exists())
                .andExpect(jsonPath("$.fieldErrors.stateCode").exists())
                .andExpect(jsonPath("$.fieldErrors.zipCode").exists());

        when(customerRepository.findById("c-1")).thenReturn(Optional.of(
                Customer.builder().id("c-1").firstname("P").lastname("M").addresses(new ArrayList<>()).build()
        ));
        mvc.perform(patch("/api/v1/customers/me/addresses/missing-id/default")
                        .header("X-User-Id", "c-1"))
                .andExpect(status().isNotFound());

        // GET /api/v1/auth/verify-email rejects invalid token with 400 (never 405/500)
        mvc.perform(get("/api/v1/auth/verify-email?token=bad-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Unsupported HTTP method returns 405 Method Not Allowed cleanly
        mvc.perform(get("/api/v1/auth/login"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }
}
