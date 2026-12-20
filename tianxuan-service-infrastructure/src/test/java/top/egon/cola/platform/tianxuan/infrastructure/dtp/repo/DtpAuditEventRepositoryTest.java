package top.egon.cola.platform.tianxuan.infrastructure.dtp.repo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.dao.DtpAuditEventDAO;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.po.DtpAuditEventPO;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DtpAuditEventRepositoryTest {

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void queryPageDelegatesToExplicitNamedMapperQueriesUnderTenantScope() {
        MDC.put("tenantId", "9");
        DtpAuditEventDAO dao = mock(DtpAuditEventDAO.class);
        EgonColaMybatisPlusProperties properties = new EgonColaMybatisPlusProperties();
        DtpAuditEventRepository repository = new DtpAuditEventRepository(dao, properties);

        DtpAuditEventPO row = DtpAuditEventPO.builder()
                .id(1001L)
                .tenantId(9L)
                .eventId("evt-1")
                .appName("tianxuan-service")
                .instanceId("pod-1")
                .executorName("asyncExecutor")
                .executorKind("PLATFORM_THREAD_POOL")
                .operator("admin")
                .operationType("RESIZE")
                .occurredAt(Instant.parse("2026-12-14T00:00:00Z"))
                .build();
        when(dao.countActivePage("tianxuan-service", null, "asyncExecutor", null)).thenReturn(1L);
        when(dao.selectActivePage("tianxuan-service", null, "asyncExecutor", null, 0L, 20)).thenReturn(List.of(row));

        var page = repository.queryPage(" tianxuan-service ", " ", "asyncExecutor", null, 1, 20);

        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getRecords()).containsExactly(row);
        verify(dao).countActivePage("tianxuan-service", null, "asyncExecutor", null);
        verify(dao).selectActivePage("tianxuan-service", null, "asyncExecutor", null, 0L, 20);
    }

    @Test
    void queryPageAllowsLargePageSizesWithoutUpperCap() {
        MDC.put("tenantId", "9");
        DtpAuditEventDAO dao = mock(DtpAuditEventDAO.class);
        EgonColaMybatisPlusProperties properties = new EgonColaMybatisPlusProperties();
        DtpAuditEventRepository repository = new DtpAuditEventRepository(dao, properties);

        when(dao.countActivePage("tianxuan-service", null, null, null)).thenReturn(1L);
        when(dao.selectActivePage("tianxuan-service", null, null, null, 0L, 1000)).thenReturn(List.of());

        var page = repository.queryPage("tianxuan-service", null, null, null, 1, 1000);

        assertThat(page.getSize()).isEqualTo(1000L);
        verify(dao).selectActivePage("tianxuan-service", null, null, null, 0L, 1000);
    }
}
