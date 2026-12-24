package in.pandac.ecommerce.cod;

import in.pandac.ecommerce.cod.CodEligibilityService.CodEligibilityRequest;
import in.pandac.ecommerce.cod.CodEligibilityService.CodEligibilityResponse;
import in.pandac.ecommerce.order.DownstreamOrderGateway;
import in.pandac.ecommerce.product.ProductCatalogResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class CodController {

    private final CodEligibilityService codEligibilityService;
    private final DownstreamOrderGateway downstreamGateway;

    @PostMapping("/cod-eligibility")
    public ResponseEntity<CodEligibilityResponse> checkCodEligibility(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestBody(required = false) CodEligibilityRequest request
    ) {
        List<ProductCatalogResponse> products = new ArrayList<>();
        if (request != null && request.productIds() != null) {
            for (Integer pid : request.productIds()) {
                if (pid != null) {
                    try {
                        products.add(downstreamGateway.findProductById(pid));
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return ResponseEntity.ok(codEligibilityService.evaluate(
                request != null ? request.amount() : null,
                request != null ? request.zipCode() : null,
                requesterId,
                products
        ));
    }
}
