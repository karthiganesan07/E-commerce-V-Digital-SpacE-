package in.pandac.ecommerce.payment;

import in.pandac.ecommerce.configuration.RazorpayProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments/razorpay")
@RequiredArgsConstructor
public class RazorpayConfigController {

    private final RazorpayProperties properties;

    @GetMapping("/config")
    public ResponseEntity<RazorpayPublicConfig> getPublicConfig() {
        String keyId = properties.isConfigured() ? properties.getKeyId() : "";
        return ResponseEntity.ok(new RazorpayPublicConfig(
                keyId,
                properties.isConfigured(),
                properties.getCurrency(),
                properties.isTestMode() ? "TEST" : "LIVE"
        ));
    }

    public record RazorpayPublicConfig(
            String keyId,
            boolean configured,
            String currency,
            String mode
    ) {}
}
