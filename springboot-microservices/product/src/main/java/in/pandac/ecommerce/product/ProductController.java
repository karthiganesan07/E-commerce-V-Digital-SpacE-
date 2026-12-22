package in.pandac.ecommerce.product;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService service;

    @PostMapping
    public ResponseEntity<Integer> createProduct(@RequestBody @Valid ProductRequest request) {
        return ResponseEntity.ok(service.createProduct(request));
    }

    @PutMapping("/{product-id}")
    public ResponseEntity<ProductResponse> updateProduct(
            @PathVariable("product-id") Integer productId,
            @RequestBody @Valid ProductRequest request
    ) {
        return ResponseEntity.ok(service.updateProduct(productId, request));
    }

    @DeleteMapping("/{product-id}")
    public ResponseEntity<Void> deleteProduct(@PathVariable("product-id") Integer productId) {
        service.softDeleteProduct(productId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{product-id}/restore")
    public ResponseEntity<ProductResponse> restoreProduct(@PathVariable("product-id") Integer productId) {
        return ResponseEntity.ok(service.restoreProduct(productId));
    }

    @GetMapping("/low-stock")
    public ResponseEntity<List<ProductResponse>> lowStockProducts() {
        return ResponseEntity.ok(service.findLowStockProducts());
    }

    @PostMapping("/purchase")
    public ResponseEntity<List<ProductPurchaseResponse>> purchaseProducts(
            @RequestBody List<ProductPurchaseRequest> request
    ) {
        return ResponseEntity.ok(service.purchaseProducts(request));
    }

    @PostMapping("/restore-stock")
    public ResponseEntity<Void> restoreStock(@RequestBody @Valid StockRestoreRequest request) {
        service.restoreStock(request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{product-id}")
    public ResponseEntity<ProductResponse> findById(@PathVariable("product-id") Integer productId) {
        return ResponseEntity.ok(service.findById(productId));
    }

    @GetMapping
    public ResponseEntity<?> findAll(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String subcategory,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) Boolean featured,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String stock,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false, defaultValue = "false") boolean includeInactive,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        boolean allowInactive = includeInactive && "ADMIN".equalsIgnoreCase(userRole);
        if (page != null || size != null) {
            return ResponseEntity.ok(service.searchPaged(
                    search,
                    category,
                    subcategory,
                    brand,
                    featured,
                    minPrice,
                    maxPrice,
                    stock,
                    sort,
                    allowInactive,
                    page != null ? page : 0,
                    size != null ? size : 12
            ));
        }
        return ResponseEntity.ok(service.searchList(
                search,
                category,
                subcategory,
                brand,
                featured,
                minPrice,
                maxPrice,
                stock,
                sort,
                allowInactive
        ));
    }
}
