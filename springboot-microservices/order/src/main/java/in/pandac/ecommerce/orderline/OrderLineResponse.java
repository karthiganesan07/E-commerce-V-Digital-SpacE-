package in.pandac.ecommerce.orderline;

import java.math.BigDecimal;

public record OrderLineResponse(
        Integer id,
        Integer productId,
        String productName,
        BigDecimal unitPrice,
        double quantity,
        BigDecimal lineTotal,
        BigDecimal bulkDiscountAmount,
        String appliedBulkRuleName
) {
    public OrderLineResponse(
            Integer id,
            Integer productId,
            String productName,
            BigDecimal unitPrice,
            double quantity,
            BigDecimal lineTotal
    ) {
        this(id, productId, productName, unitPrice, quantity, lineTotal, BigDecimal.ZERO, null);
    }
}
