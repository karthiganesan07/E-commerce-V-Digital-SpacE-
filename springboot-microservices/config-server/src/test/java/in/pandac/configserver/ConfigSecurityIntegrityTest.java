package in.pandac.configserver;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigSecurityIntegrityTest {

    private static final Path CONFIG_DIR = Path.of("src/main/resources/configurations");

    @Test
    void configFilesContainZeroHardcodedAdminCredentialsOrWildcardCors() throws Exception {
        assertThat(Files.isDirectory(CONFIG_DIR)).isTrue();
        List<Path> ymlFiles;
        try (var stream = Files.list(CONFIG_DIR)) {
            ymlFiles = stream.filter(p -> p.toString().endsWith(".yml")).toList();
        }
        assertThat(ymlFiles).hasSizeGreaterThanOrEqualTo(8);

        for (Path yml : ymlFiles) {
            String content = Files.readString(yml);
            assertThat(content)
                    .as("No hardcoded admin password in %s", yml.getFileName())
                    .doesNotContainPattern("(?i)password\\s*:\\s*[\"']?admin[\"']?\\s*$");
            assertThat(content)
                    .as("No wildcard CORS origin in %s", yml.getFileName())
                    .doesNotContain("allowed-origins: \"*\"")
                    .doesNotContain("allowedOrigins: \"*\"")
                    .doesNotContain("allowedOrigins: '*'")
                    .doesNotContain("allowed-origins: \"\\\"*\\\"\"");
        }
    }

    @Test
    void gatewayConfigDeclaresAllDeskForgeRoutesAndSecurityEnvVars() throws Exception {
        String gatewayYml = Files.readString(CONFIG_DIR.resolve("gateway-service.yml"));

        assertThat(gatewayYml)
                .contains("${JWT_SECRET}")
                .contains("${CORS_ALLOWED_ORIGINS:http://localhost:5174}")
                .contains("/api/v1/auth/**")
                .contains("/api/v1/products/**")
                .contains("/api/v1/categories/**")
                .contains("/api/v1/wishlist/**")
                .contains("/api/v1/coupons/**")
                .contains("/api/v1/orders/**")
                .contains("/api/v1/invoices/**")
                .contains("/api/v1/admin/invoices/**")
                .contains("/api/v1/payments/**")
                .contains("/api/v1/notifications/**")
                .contains("/api/v1/ai/**")
                .contains("/api/v1/admin/analytics/**")
                .contains("/api/v1/admin/export/**")
                .contains("/api/v1/admin/audit-logs/**");
    }

    @Test
    void serviceYamlFilesUseDdlValidateAndEnvCredentials() throws Exception {
        for (String svc : List.of("product-service.yml", "order-service.yml", "payment-service.yml")) {
            String yml = Files.readString(CONFIG_DIR.resolve(svc));
            assertThat(yml)
                    .as("%s uses Hibernate validate and env DB credentials", svc)
                    .contains("ddl-auto: validate")
                    .contains("${DB_USERNAME}")
                    .contains("${DB_PASSWORD}");
        }
        String customerYml = Files.readString(CONFIG_DIR.resolve("customer-service.yml"));
        assertThat(customerYml)
                .contains("${JWT_SECRET}")
                .contains("${ADMIN_BOOTSTRAP_EMAIL:}")
                .contains("${ADMIN_BOOTSTRAP_PASSWORD:}");
        String notifYml = Files.readString(CONFIG_DIR.resolve("notification-service.yml"));
        assertThat(notifYml).contains("MAIL_ENABLED:false");
        String appYml = Files.readString(CONFIG_DIR.resolve("application.yml"));
        assertThat(appYml)
                .contains("prometheus:")
                .contains("INTERNAL_SERVICE_TOKEN")
                .contains("show-details: never");
        String discYml = Files.readString(CONFIG_DIR.resolve("discovery-service.yml"));
        assertThat(discYml)
                .doesNotContain(",env")
                .contains("show-details: never");
        String gatewayYml = Files.readString(CONFIG_DIR.resolve("gateway-service.yml"));
        assertThat(gatewayYml)
                .doesNotContain("eureka-web")
                .doesNotContain(",gateway")
                .contains("INTERNAL_SERVICE_TOKEN")
                .contains("show-details: never");
        String orderYml = Files.readString(CONFIG_DIR.resolve("order-service.yml"));
        assertThat(orderYml)
                .contains("billing:")
                .contains("${BILLING_SELLER_GSTIN:}")
                .contains("${BILLING_SELLER_ADDRESS:}")
                .contains("${BILLING_DEFAULT_GST_RATE:18.00}");
    }
}
