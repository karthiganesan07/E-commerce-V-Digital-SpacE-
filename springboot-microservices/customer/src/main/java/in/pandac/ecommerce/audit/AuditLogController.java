package in.pandac.ecommerce.audit;

import in.pandac.ecommerce.audit.AuditLogService.AuditLogRequest;
import in.pandac.ecommerce.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogService service;

    @GetMapping
    public ResponseEntity<List<AuditLog>> findRecent(
            @RequestParam(required = false) String entityType,
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Administrator privileges are required to view audit logs.");
        }
        return ResponseEntity.ok(service.findRecent(entityType));
    }

    @PostMapping
    public ResponseEntity<AuditLog> record(
            @RequestBody AuditLogRequest request,
            @RequestHeader(value = "X-User-Id", required = false) String actorId,
            @RequestHeader(value = "X-User-Email", required = false) String actorEmail,
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Administrator privileges are required to record audit logs.");
        }
        return ResponseEntity.ok(service.record(request, actorId, actorEmail));
    }
}
