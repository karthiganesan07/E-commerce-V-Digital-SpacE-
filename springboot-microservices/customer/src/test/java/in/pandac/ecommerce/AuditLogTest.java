package in.pandac.ecommerce;

import in.pandac.ecommerce.audit.AuditLog;
import in.pandac.ecommerce.audit.AuditLogRepository;
import in.pandac.ecommerce.audit.AuditLogService;
import in.pandac.ecommerce.audit.AuditLogService.AuditLogRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogTest {

    @Mock
    private AuditLogRepository repository;

    private AuditLogService service;

    @BeforeEach
    void setUp() {
        service = new AuditLogService(repository);
    }

    @Test
    void record_savesActorAndActionWithTimestamp() {
        when(repository.save(any(AuditLog.class))).thenAnswer(inv -> {
            AuditLog log = inv.getArgument(0);
            log.setId("audit-1");
            return log;
        });

        AuditLog saved = service.record(
                new AuditLogRequest(null, null, "UPDATE_ORDER_STATUS", "ORDER", "52", "CONFIRMED", "SHIPPED", "corr-1"),
                "admin-1",
                "admin@deskforge.test"
        );

        assertThat(saved.getId()).isEqualTo("audit-1");
        assertThat(saved.getActorId()).isEqualTo("admin-1");
        assertThat(saved.getAction()).isEqualTo("UPDATE_ORDER_STATUS");
        assertThat(saved.getTimestamp()).isNotNull();
    }

    @Test
    void findRecent_filtersByEntityTypeWhenProvided() {
        AuditLog entry = AuditLog.builder().id("a1").entityType("ORDER").timestamp(Instant.now()).build();
        when(repository.findTop150ByEntityTypeIgnoreCaseOrderByTimestampDesc("ORDER")).thenReturn(List.of(entry));

        assertThat(service.findRecent("ORDER")).hasSize(1);
    }
}
