package in.pandac.ecommerce;

import com.razorpay.RazorpayClient;
import in.pandac.ecommerce.configuration.RazorpayProperties;
import in.pandac.ecommerce.payment.RazorpayConfigController;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RazorpayConfigTest {

    @EnableConfigurationProperties(RazorpayProperties.class)
    static class PropsConfig {
    }

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(PropsConfig.class);

    @Test
    void bindsEnvironmentPropertiesAndRedactsSecretInToString() {
        contextRunner
                .withPropertyValues(
                        "razorpay.key-id=dummy_test_key_id",
                        "razorpay.key-secret=dummy_secret_value",
                        "razorpay.currency=INR",
                        "razorpay.mode=TEST"
                )
                .run(ctx -> {
                    RazorpayProperties props = ctx.getBean(RazorpayProperties.class);
                    assertThat(props.isConfigured()).isTrue();
                    assertThat(props.isTestMode()).isTrue();
                    assertThat(props.getCurrency()).isEqualTo("INR");
                    assertThat(props.getKeyId()).isEqualTo("dummy_test_key_id");
                    assertThat(props.toString()).doesNotContain("dummy_secret_value");
                    assertThat(props.toString()).contains("[REDACTED]");
                });
    }

    @Test
    void razorpaySdkInitializesCleanlyWithCredentialsAndPublicEndpointNeverExposesSecret() throws Exception {
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_dummy_id");
        props.setKeySecret("dummy_secret_must_never_leak");
        props.setCurrency("INR");
        props.setMode("TEST");

        RazorpayClient client = new RazorpayClient(props.getKeyId(), props.getKeySecret(), true);
        assertThat(client).isNotNull();

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new RazorpayConfigController(props)).build();
        mockMvc.perform(get("/api/v1/payments/razorpay/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyId").value("rzp_test_dummy_id"))
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.mode").value("TEST"))
                .andExpect(jsonPath("$.keySecret").doesNotExist())
                .andExpect(jsonPath("$.webhookSecret").doesNotExist());
    }

    @Test
    void webhookSecretDoesNotFallBackToKeySecret() {
        RazorpayProperties props = new RazorpayProperties();
        props.setKeyId("rzp_test_dummy_id");
        props.setKeySecret("api_key_secret_only");
        props.setWebhookSecret("");

        assertThat(props.isWebhookConfigured()).isFalse();
        assertThat(props.resolveWebhookSecret()).isEmpty();

        props.setWebhookSecret("dedicated_webhook_secret_value");
        assertThat(props.isWebhookConfigured()).isTrue();
        assertThat(props.resolveWebhookSecret()).isEqualTo("dedicated_webhook_secret_value");
        assertThat(props.toString()).doesNotContain("dedicated_webhook_secret_value");
    }
}
