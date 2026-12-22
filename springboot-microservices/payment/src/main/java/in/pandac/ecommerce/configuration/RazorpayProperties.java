package in.pandac.ecommerce.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "razorpay")
public class RazorpayProperties {

    private String keyId = "";
    private String keySecret = "";
    private String webhookSecret = "";
    private String currency = "INR";
    private String mode = "TEST";

    public boolean isConfigured() {
        return keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank();
    }

    public boolean isTestMode() {
        if (keyId != null && keyId.startsWith("rzp_live_")) {
            return false;
        }
        return (keyId != null && keyId.startsWith("rzp_test_")) || "TEST".equalsIgnoreCase(mode);
    }

    public boolean isWebhookConfigured() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    /**
     * Returns only the dedicated Razorpay webhook secret.
     * Never falls back to keySecret so webhook verification fails closed if unconfigured.
     */
    public String resolveWebhookSecret() {
        return (webhookSecret != null && !webhookSecret.isBlank()) ? webhookSecret.trim() : "";
    }

    @Override
    public String toString() {
        return "RazorpayProperties{" +
                "configured=" + isConfigured() +
                ", testMode=" + isTestMode() +
                ", currency='" + currency + '\'' +
                ", keyId='" + (keyId != null && !keyId.isBlank() ? "[PRESENT]" : "[EMPTY]") + '\'' +
                ", webhookConfigured=" + isWebhookConfigured() +
                ", keySecret='[REDACTED]'" +
                ", webhookSecret='[REDACTED]'" +
                '}';
    }
}
