package in.pandac.ecommerce.pricing;

import in.pandac.ecommerce.pricing.BulkPricingDtos.BulkPricingRuleRequest;
import in.pandac.ecommerce.pricing.BulkPricingDtos.BulkPricingRuleResponse;
import in.pandac.ecommerce.pricing.BulkPricingDtos.BulkQuoteRequest;
import in.pandac.ecommerce.pricing.BulkPricingDtos.BulkQuoteResponse;
import in.pandac.ecommerce.pricing.BulkPricingDtos.ProductBulkTierPreview;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bulk-pricing")
@RequiredArgsConstructor
public class BulkPricingController {

    private final BulkPricingService bulkPricingService;

    @GetMapping("/product/{productId}")
    public ResponseEntity<List<ProductBulkTierPreview>> getProductTiers(@PathVariable Integer productId) {
        return ResponseEntity.ok(bulkPricingService.getProductTiers(productId));
    }

    @PostMapping("/quote")
    public ResponseEntity<BulkQuoteResponse> quoteCartOrOrder(@RequestBody @Valid BulkQuoteRequest request) {
        return ResponseEntity.ok(bulkPricingService.quoteCartOrOrder(request));
    }

    @GetMapping
    public ResponseEntity<List<BulkPricingRuleResponse>> listAllRules(
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(bulkPricingService.listAllRules(requesterRole));
    }

    @PostMapping
    public ResponseEntity<BulkPricingRuleResponse> createRule(
            @RequestBody @Valid BulkPricingRuleRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bulkPricingService.createRule(request, requesterRole));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BulkPricingRuleResponse> updateRule(
            @PathVariable Long id,
            @RequestBody @Valid BulkPricingRuleRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(bulkPricingService.updateRule(id, request, requesterRole));
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<BulkPricingRuleResponse> toggleRule(
            @PathVariable Long id,
            @RequestParam(required = false) Boolean active,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(bulkPricingService.toggleRule(id, active, requesterRole));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRule(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        bulkPricingService.deleteRule(id, requesterRole);
        return ResponseEntity.noContent().build();
    }
}
