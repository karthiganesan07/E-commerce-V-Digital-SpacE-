package in.pandac.ecommerce.product;

import java.util.List;

public record StockRestoreRequest(
        String orderReference,
        List<PurchaseRequest> items
) {
}
