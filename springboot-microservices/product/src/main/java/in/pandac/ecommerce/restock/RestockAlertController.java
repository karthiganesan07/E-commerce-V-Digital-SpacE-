package in.pandac.ecommerce.restock;

import in.pandac.ecommerce.restock.RestockDtos.RestockSubscriptionResponse;
import in.pandac.ecommerce.restock.RestockDtos.SubscribeRestockRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/restock-alerts")
@RequiredArgsConstructor
public class RestockAlertController {

    private final RestockAlertService restockAlertService;

    @GetMapping("/me")
    public ResponseEntity<List<RestockSubscriptionResponse>> listMine(
            @RequestHeader(value = "X-User-Id", required = false) String userId
    ) {
        return ResponseEntity.ok(restockAlertService.listMySubscriptions(userId));
    }

    @PostMapping("/{productId}")
    public ResponseEntity<RestockSubscriptionResponse> subscribe(
            @PathVariable Integer productId,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestBody(required = false) SubscribeRestockRequest request
    ) {
        boolean notifyInApp = request == null || request.notifyInApp() == null || request.notifyInApp();
        boolean notifyEmail = request == null || request.notifyEmail() == null || request.notifyEmail();
        return ResponseEntity.ok(
                restockAlertService.subscribe(productId, userId, userEmail, notifyInApp, notifyEmail)
        );
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<RestockSubscriptionResponse> unsubscribe(
            @PathVariable Integer productId,
            @RequestHeader(value = "X-User-Id", required = false) String userId
    ) {
        return ResponseEntity.ok(restockAlertService.unsubscribe(productId, userId));
    }
}
