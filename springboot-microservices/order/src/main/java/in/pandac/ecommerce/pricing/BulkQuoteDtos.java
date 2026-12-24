package in.pandac.ecommerce.pricing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

public final class BulkQuoteDtos {

    private BulkQuoteDtos() {}

    public record BulkQuoteItemRequest(Integer productId, Integer quantity) {}

    public record BulkQuoteRequest(List<BulkQuoteItemRequest> items) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BulkQuoteLineResponse(
            Integer productId,
            int quantity,
            BigDecimal baseUnitPrice,
            BigDecimal bulkUnitPrice,
            BigDecimal unitDiscount,
            BigDecimal lineTotal,
            BigDecimal lineBulkSavings,
            Long appliedRuleId,
            String appliedRuleName
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BulkQuoteResponse(
            BigDecimal baseSubtotal,
            BigDecimal bulkDiscountTotal,
            BigDecimal subtotalAfterBulk,
            List<BulkQuoteLineResponse> lines
    ) {}
}
