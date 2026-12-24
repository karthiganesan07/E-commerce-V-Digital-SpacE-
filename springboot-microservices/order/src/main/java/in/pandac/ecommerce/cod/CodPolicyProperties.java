package in.pandac.ecommerce.cod;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.cod")
public class CodPolicyProperties {

    private boolean enabled = true;
    private BigDecimal minOrderAmount = new BigDecimal("199.00");
    private BigDecimal maxOrderAmount = new BigDecimal("50000.00");
    private List<String> disallowedCategories = List.of("Gift Cards", "Digital Downloads");
    private List<String> blockedPinPrefixes = List.of("999");
    private String allowedPinRegex = "^[1-9][0-9]{5}$";
    private int maxActiveUnpaidCodOrdersPerCustomer = 2;
}
