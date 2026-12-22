package in.pandac.ecommerce.admin;

import in.pandac.ecommerce.admin.AdminOpsService.AdminAnalyticsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminOpsController {

    private final AdminOpsService service;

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
}
