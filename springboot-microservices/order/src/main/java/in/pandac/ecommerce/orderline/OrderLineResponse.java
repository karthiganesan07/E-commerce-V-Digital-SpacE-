package in.pandac.ecommerce.orderline;

import java.math.BigDecimal;

public record OrderLineResponse(
        Integer id,
        Integer productId,
        String productName,
        BigDecimal unitPrice,
        double quantity,
        BigDecimal lineTotal
) {
}
