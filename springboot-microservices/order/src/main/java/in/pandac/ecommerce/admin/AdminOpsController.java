package in.pandac.ecommerce.admin;

import in.pandac.ecommerce.admin.AdminOpsService.AdminAnalyticsResponse;
import in.pandac.ecommerce.order.OrderResponse;
import in.pandac.ecommerce.order.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminOpsController {

    private final AdminOpsService service;
    private final org.springframework.beans.factory.ObjectProvider<OrderService> orderServiceProvider;

    public AdminOpsController(AdminOpsService service) {
        this.service = service;
        this.orderServiceProvider = null;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AdminOpsController(
            AdminOpsService service,
            org.springframework.beans.factory.ObjectProvider<OrderService> orderServiceProvider
    ) {
        this.service = service;
        this.orderServiceProvider = orderServiceProvider;
    }

    @GetMapping("/analytics")
    public ResponseEntity<AdminAnalyticsResponse> getAnalytics(
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        return ResponseEntity.ok(service.getAnalytics(role));
    }

    @GetMapping(value = "/export/orders.csv", produces = "text/csv")
    public ResponseEntity<byte[]> exportOrdersCsv(
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        String csv = service.exportOrdersCsv(role);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"v-digital-space-orders.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping(value = "/export/inventory.csv", produces = "text/csv")
    public ResponseEntity<byte[]> exportInventoryCsv(
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        String csv = service.exportInventoryCsv(role);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"v-digital-space-inventory.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/orders/{orderId}/collect-cod")
    public ResponseEntity<OrderResponse> collectCod(
            @PathVariable Integer orderId,
            @RequestHeader(value = "X-User-Id", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestBody(required = false) Map<String, String> body
    ) {
        OrderService orderService = orderServiceProvider != null ? orderServiceProvider.getIfAvailable() : null;
        if (orderService == null) {
            throw new IllegalStateException("OrderService bean is unavailable");
        }
        String ref = body != null ? body.get("collectionReference") : null;
        return ResponseEntity.ok(orderService.collectCodOrder(orderId, adminId, role, ref));
    }
}
