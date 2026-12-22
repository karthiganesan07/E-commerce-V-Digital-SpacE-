package in.pandac.ecommerce.audit;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AuditLogRepository extends MongoRepository<AuditLog, String> {

    List<AuditLog> findTop150ByOrderByTimestampDesc();

    List<AuditLog> findTop150ByEntityTypeIgnoreCaseOrderByTimestampDesc(String entityType);
}
