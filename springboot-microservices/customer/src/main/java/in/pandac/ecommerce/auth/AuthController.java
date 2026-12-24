package in.pandac.ecommerce.auth;

import in.pandac.ecommerce.auth.AuthDtos.AuthResponse;
import in.pandac.ecommerce.auth.AuthDtos.AuthSession;
import in.pandac.ecommerce.auth.AuthDtos.ForgotPasswordRequest;
import in.pandac.ecommerce.auth.AuthDtos.GenericMessageResponse;
import in.pandac.ecommerce.auth.AuthDtos.LoginRequest;
import in.pandac.ecommerce.auth.AuthDtos.RegisterRequest;
import in.pandac.ecommerce.auth.AuthDtos.ResendVerificationRequest;
import in.pandac.ecommerce.auth.AuthDtos.ResetPasswordRequest;
import in.pandac.ecommerce.auth.AuthDtos.TokenValidationResponse;
import in.pandac.ecommerce.auth.AuthDtos.VerifyEmailRequest;
import in.pandac.ecommerce.auth.AuthDtos.VerifyEmailResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody @Valid RegisterRequest request) {
        AuthSession session = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, authService.buildRefreshCookie(session.refreshToken()).toString())
                .body(session.response());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody @Valid LoginRequest request) {
        AuthSession session = authService.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, authService.buildRefreshCookie(session.refreshToken()).toString())
                .body(session.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = AuthService.REFRESH_COOKIE_NAME, required = false) String refreshToken
    ) {
        AuthSession session = authService.refresh(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, authService.buildRefreshCookie(session.refreshToken()).toString())
                .body(session.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = AuthService.REFRESH_COOKIE_NAME, required = false) String refreshToken
    ) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, authService.clearRefreshCookie().toString())
                .build();
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<GenericMessageResponse> forgotPassword(
            @RequestBody @Valid ForgotPasswordRequest request
    ) {
        return ResponseEntity.ok(authService.forgotPassword(request.email()));
    }

    @GetMapping("/reset-password/validate")
    public ResponseEntity<TokenValidationResponse> validateResetToken(
            @RequestParam(value = "token", required = false) String token
    ) {
        return ResponseEntity.ok(authService.validateResetToken(token));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<GenericMessageResponse> resetPassword(
            @RequestBody @Valid ResetPasswordRequest request
    ) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }

    @GetMapping("/verify-email")
    public ResponseEntity<VerifyEmailResponse> verifyEmailGet(
            @RequestParam(value = "token", required = false) String token
    ) {
        return ResponseEntity.ok(authService.verifyEmail(token));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<VerifyEmailResponse> verifyEmailPost(
            @RequestParam(value = "token", required = false) String queryToken,
            @RequestBody(required = false) VerifyEmailRequest request
    ) {
        String effective = (request != null && request.token() != null && !request.token().isBlank())
                ? request.token()
                : queryToken;
        return ResponseEntity.ok(authService.verifyEmail(effective));
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<GenericMessageResponse> resendVerification(
            @RequestBody @Valid ResendVerificationRequest request
    ) {
        return ResponseEntity.ok(authService.resendVerification(request.email()));
    }
}
