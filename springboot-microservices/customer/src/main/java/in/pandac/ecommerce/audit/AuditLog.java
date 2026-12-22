package in.pandac.ecommerce.audit;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Getter
@Setter
@Document(collection = "audit_log")
public class AuditLog {

    @Id
    private String id;

    private String actorId;

    private String actorEmail;

    @Indexed
    private String action;

    @Indexed
    private String entityType;

    private String entityId;

    private String beforeSummary;

    private String afterSummary;

    private String correlationId;

    @Indexed
    private Instant timestamp;
}
