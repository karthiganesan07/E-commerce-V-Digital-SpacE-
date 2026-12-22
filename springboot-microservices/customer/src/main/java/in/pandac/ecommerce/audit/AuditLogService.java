package in.pandac.ecommerce.audit;

import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository repository;

    public AuditLog record(AuditLogRequest req, String headerActorId, String headerActorEmail) {
        String actorId = (headerActorId != null && !headerActorId.isBlank()) ? headerActorId : req.actorId();
        String actorEmail = (headerActorEmail != null && !headerActorEmail.isBlank()) ? headerActorEmail : req.actorEmail();
        String cid = (req.correlationId() != null && !req.correlationId().isBlank())
                ? req.correlationId()
                : MDC.get("correlationId");

        AuditLog entry = AuditLog.builder()
                .actorId(actorId)
                .actorEmail(actorEmail)
                .action(req.action())
                .entityType(req.entityType())
                .entityId(req.entityId())
                .beforeSummary(req.beforeSummary())
                .afterSummary(req.afterSummary())
                .correlationId(cid)
                .timestamp(Instant.now())
                .build();
        return repository.save(entry);
    }

    public List<AuditLog> findRecent(String entityType) {
        if (entityType != null && !entityType.isBlank()) {
            return repository.findTop150ByEntityTypeIgnoreCaseOrderByTimestampDesc(entityType.trim());
        }
        return repository.findTop150ByOrderByTimestampDesc();
    }

    public record AuditLogRequest(
            String actorId,
            String actorEmail,
            String action,
            String entityType,
            String entityId,
            String beforeSummary,
            String afterSummary,
            String correlationId
    ) {}
}
