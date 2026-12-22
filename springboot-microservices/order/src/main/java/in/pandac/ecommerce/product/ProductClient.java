package in.pandac.ecommerce.product;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

@FeignClient(
        name = "product-service",
        contextId = "productClient",
        url = "${application.config.product-url}"
)
public interface ProductClient {

    @GetMapping("/{product-id}")
    ProductCatalogResponse findById(@PathVariable("product-id") Integer productId);

    @PostMapping("/purchase")
    List<PurchaseResponse> purchaseProducts(@RequestBody List<PurchaseRequest> request);

    @PostMapping("/restore-stock")
    void restoreStock(@RequestBody StockRestoreRequest request);
}
