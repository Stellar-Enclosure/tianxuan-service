package top.egon.cola.platform.tianxuan.infrastructure.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.converter.AgentObservationEventConverterImpl;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentObservationEventsPO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.repo.TianxuanAgentObservationEventsRepository;
import top.egon.cola.platform.tianxuan.infrastructure.agent.service.impl.AgentObservationDomainServiceImpl;

class AgentObservationIngestTest {
    @AfterEach
    void reset() {
        MDC.clear();
    }
    @Test
    void durableIdempotencyConflictRedactionAndTenant() {
        MDC.put("tenantId", "2");
        MDC.put("userId", "client:tianji-agent-m2m");
        var repository = mock(TianxuanAgentObservationEventsRepository.class);
        var inserted = new AtomicReference<TianxuanAgentObservationEventsPO>();
        when(repository.findEventDigest(2, "event"))
                .thenAnswer(call -> inserted.get() == null ? null : inserted.get().getDigest());
        when(repository.save(any())).thenAnswer(call -> {
            inserted.set(call.getArgument(0));
            return true;
        });
        var service = new AgentObservationDomainServiceImpl(
                repository, new AgentObservationEventConverterImpl(), new ObjectMapper().findAndRegisterModules(),
                null, null);
        var event = event(Map.of("password", "sentinel-secret", "message", "Bearer opaque.abc", "result", "done"));
        service.ingest(2, event);
        assertThat(inserted.get().getContent())
                .contains("[REDACTED]", "done")
                .doesNotContain("sentinel-secret", "opaque.abc");
        assertThat(inserted.get().getUserId()).isEqualTo("10");
        assertThat(inserted.get().getOrgId()).isEqualTo(1L);
        service.ingest(2, event);
        verify(repository, times(1)).save(any());
        assertThatThrownBy(() -> service.ingest(2, event(Map.of("result", "changed"))))
                .isInstanceOf(OrganizationApplicationException.class)
                .hasMessageContaining("different content");
        assertThatThrownBy(() -> service.ingest(3, event)).isInstanceOf(OrganizationApplicationException.class);
        assertThatThrownBy(() -> service.ingest(2, event(Map.of("userInput", "x".repeat(50000)))))
                .isInstanceOf(OrganizationApplicationException.class)
                .hasMessageContaining("48 KiB");
    }
    @Test
    void pageSizeRemainsUncappedAndLimitOnlyLoadsRemainingRows() {
        MDC.put("tenantId", "2");
        var repository = mock(TianxuanAgentObservationEventsRepository.class);
        var service = new AgentObservationDomainServiceImpl(
                repository, new AgentObservationEventConverterImpl(), new ObjectMapper().findAndRegisterModules(),
                null, null);
        var scope = AgentObservationScopeVO.unrestricted();
        var query = AgentObservationQuery.builder().pageNo(2).pageSize(10000).build();
        when(repository.countRuns(2, scope, query)).thenReturn(10017L);
        when(repository.selectRuns(2, scope, query, 17, 10000L)).thenReturn(List.of());
        assertThat(service.listRuns(2, scope, query).page().pageSize()).isEqualTo(10000);
        verify(repository).selectRuns(2, scope, query, 17, 10000L);
        var distant = AgentObservationQuery.builder().pageNo(Integer.MAX_VALUE).pageSize(Integer.MAX_VALUE).build();
        when(repository.countRuns(2, scope, distant)).thenReturn(3L);
        assertThat(service.listRuns(2, scope, distant).records()).isEmpty();
        verify(repository, never()).selectRuns(eq(2L), eq(scope), eq(distant), anyInt(), anyLong());
    }
    private static AgentObservationEventVO event(Map<String, Object> content) {
        return new AgentObservationEventVO(1, "event", "2", "10", "1", "2", "session", "turn", "run", null, "run", null,
                1L, Instant.parse("2026-12-20T00:00:00Z"), "agent", 1L, "CHAT", "RUN", "START", "agent", "RUNNING",
                null, null, null, null, null, null, null, null, null, content);
    }
}
