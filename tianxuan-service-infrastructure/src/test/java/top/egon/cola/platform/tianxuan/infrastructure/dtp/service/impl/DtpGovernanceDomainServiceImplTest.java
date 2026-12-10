package top.egon.cola.platform.tianxuan.infrastructure.dtp.service.impl;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import top.egon.cola.component.dtp.domain.model.entity.ExecutorSnapshot;
import top.egon.cola.component.dtp.domain.model.valobj.ExecutorKind;
import top.egon.cola.component.dtp.registry.IRegistry;
import top.egon.cola.component.dtp.registry.model.DtpConfigChangeMessage;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpPublishOutcome;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.observability.PrometheusDtpMetricsClient;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.po.DtpAuditEventPO;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.repo.DtpAuditEventRepository;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DtpGovernanceDomainServiceImplTest {

    @Test
    void publishResizeBroadcastsToRedisAndPersistsAuditToPostgresRepository() {
        IRegistry registry = mock(IRegistry.class);
        DtpAuditEventRepository repository = mock(DtpAuditEventRepository.class);
        PrometheusDtpMetricsClient prometheus = mock(PrometheusDtpMetricsClient.class);

        ExecutorSnapshot before = new ExecutorSnapshot();
        before.setAppName("order-service");
        before.setInstanceId("order-8081");
        before.setExecutorName("orderPool");
        before.setExecutorKind(ExecutorKind.PLATFORM_THREAD_POOL);
        before.setCorePoolSize(4);
        before.setMaximumPoolSize(8);
        when(registry.querySnapshot("order-service", "order-8081", "orderPool")).thenReturn(before);
        when(registry.publishConfigChangeWithResult(any())).thenReturn(2L);

        DtpGovernanceDomainServiceImpl service = new DtpGovernanceDomainServiceImpl(registry, repository, prometheus);
        DtpPublishOutcome outcome = service.publishResize(
                "order-service", "order-8081", "orderPool", "PLATFORM_THREAD_POOL",
                8, 16, 60L, true, 500, "alice");

        assertThat(outcome.isPublished()).isTrue();
        assertThat(outcome.getSubscriberCount()).isEqualTo(2L);

        ArgumentCaptor<DtpConfigChangeMessage> msgCaptor = ArgumentCaptor.forClass(DtpConfigChangeMessage.class);
        verify(registry).publishConfigChangeWithResult(msgCaptor.capture());
        assertThat(msgCaptor.getValue().getPayload().getCorePoolSize()).isEqualTo(8);
        assertThat(msgCaptor.getValue().getPayload().getQueueCapacity()).isEqualTo(500);

        ArgumentCaptor<DtpAuditEventPO> poCaptor = ArgumentCaptor.forClass(DtpAuditEventPO.class);
        verify(repository).save(poCaptor.capture());
        assertThat(poCaptor.getValue().getAppName()).isEqualTo("order-service");
        assertThat(poCaptor.getValue().getOperator()).isEqualTo("alice");
        assertThat(poCaptor.getValue().getOperationType()).isEqualTo("RESIZE");
        assertThat(poCaptor.getValue().getSubscriberCount()).isEqualTo(2L);
    }

    @Test
    void publishBatchResizeTargetsAllLiveInstancesHavingExecutor() {
        IRegistry registry = mock(IRegistry.class);
        DtpAuditEventRepository repository = mock(DtpAuditEventRepository.class);
        PrometheusDtpMetricsClient prometheus = mock(PrometheusDtpMetricsClient.class);

        when(registry.queryInstances("order-service")).thenReturn(Set.of("inst-1", "inst-2"));
        when(registry.querySnapshot("order-service", "inst-1", "orderPool")).thenReturn(new ExecutorSnapshot());
        when(registry.querySnapshot("order-service", "inst-2", "orderPool")).thenReturn(new ExecutorSnapshot());
        when(registry.publishConfigChangeWithResult(any())).thenReturn(2L);

        DtpGovernanceDomainServiceImpl service = new DtpGovernanceDomainServiceImpl(registry, repository, prometheus);
        DtpPublishOutcome outcome = service.publishBatchResize(
                "order-service", "orderPool", "PLATFORM_THREAD_POOL", 4, 16, null, null, null, "alice");

        assertThat(outcome.getTargetInstances()).isEqualTo(2);
        assertThat(outcome.isPublished()).isTrue();
        verify(registry, times(2)).publishConfigChangeWithResult(any());
        verify(repository, times(2)).save(any());
    }
}
