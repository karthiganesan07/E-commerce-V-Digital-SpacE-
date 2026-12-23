package in.pandac.ecommerce.invoice;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * Seller and GST billing settings loaded from environment variables.
 * Seller GSTIN, address, state, and email intentionally default to blank so
 * no fabricated legal/tax details ever appear on generated invoices.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.billing")
public class BillingProperties {

    private String sellerName = "V DigitaL SpacE";
    private String sellerGstin = "";
    private String sellerAddress = "";
    private String sellerState = "";
    private String sellerStateCode = "";
    private String sellerEmail = "";
    private String currency = "INR";
    private BigDecimal defaultGstRate = new BigDecimal("18.00");
    private boolean taxInclusive = true;
    private String defaultSupplyType = "INTRA_STATE";

    public String normalizedGstin() {
        return blankToNull(sellerGstin);
    }

    public String normalizedAddress() {
        return blankToNull(sellerAddress);
    }

    public String normalizedState() {
        return blankToNull(sellerState);
    }

    public String normalizedStateCode() {
        return blankToNull(sellerStateCode);
    }

    public String normalizedEmail() {
        return blankToNull(sellerEmail);
    }

    public String normalizedSellerName() {
        String name = blankToNull(sellerName);
        return name != null ? name : "V DigitaL SpacE";
    }

    public BigDecimal safeGstRate() {
        if (defaultGstRate == null || defaultGstRate.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return defaultGstRate;
    }

    private String blankToNull(String val) {
        if (val == null) return null;
        String trimmed = val.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
