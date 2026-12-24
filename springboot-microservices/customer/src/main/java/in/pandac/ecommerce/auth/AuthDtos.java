package in.pandac.ecommerce.auth;

import in.pandac.ecommerce.customer.Address;
import in.pandac.ecommerce.customer.CustomerResponse;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank(message = "Firstname is required")
            String firstname,
            @NotBlank(message = "Lastname is required")
            String lastname,
            @NotBlank(message = "Email is required")
            @Email(message = "Email must be valid")
            String email,
            @NotBlank(message = "Password is required")
            @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
            String password,
            Address address
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Email must be valid")
            String email,
            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record AuthResponse(
            String accessToken,
            String tokenType,
            long expiresInSeconds,
            CustomerResponse user
    ) {}

    public record ProfileUpdateRequest(
            @NotBlank(message = "Firstname is required")
            String firstname,
            @NotBlank(message = "Lastname is required")
            String lastname,
            Address address
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Email must be valid")
            String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required")
            String token,
            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
            String newPassword
    ) {}

    public record VerifyEmailRequest(
            @NotBlank(message = "Verification token is required")
            String token
    ) {}

    public record ResendVerificationRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Email must be valid")
            String email
    ) {}

    public record GenericMessageResponse(String message) {}

    public record TokenValidationResponse(boolean valid, String message) {}

    public record VerifyEmailResponse(String message, boolean verified, CustomerResponse user) {}

    public record AuthSession(AuthResponse response, String refreshToken) {}
}
