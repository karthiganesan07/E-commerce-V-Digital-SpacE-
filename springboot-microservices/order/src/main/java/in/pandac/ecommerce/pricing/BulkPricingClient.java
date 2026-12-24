package in.pandac.ecommerce.pricing;

import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteRequest;
import in.pandac.ecommerce.pricing.BulkQuoteDtos.BulkQuoteResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "product-service",
        contextId = "bulkPricingClient",
        url = "${application.config.bulk-pricing-url:http://localhost:8050/api/v1/bulk-pricing}"
)
public interface BulkPricingClient {

    @PostMapping("/quote")
    BulkQuoteResponse quote(@RequestBody BulkQuoteRequest request);
}
