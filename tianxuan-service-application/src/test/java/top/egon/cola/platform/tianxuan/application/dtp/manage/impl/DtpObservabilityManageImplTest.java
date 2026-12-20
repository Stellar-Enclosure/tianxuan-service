package top.egon.cola.platform.tianxuan.application.dtp.manage.impl;

import org.junit.jupiter.api.Test;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.command.ResizeDtpExecutorCommand;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.command.UpdateDtpVirtualLimitCommand;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.query.DtpAuditQuery;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpPublishOutcome;
import top.egon.cola.platform.tianxuan.domain.dtp.service.DtpGovernanceDomainService;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DtpObservabilityManageImplTest {

    @Test
    void rejectsWildcardIdentifiersAndInvalidPoolBounds() {
        DtpGovernanceDomainService domainService = mock(DtpGovernanceDomainService.class);
        DtpObservabilityManageImpl manage = new DtpObservabilityManageImpl(domainService);

        IllegalArgumentException appEx = assertThrows(IllegalArgumentException.class,
                () -> manage.listExecutors("*", "inst-1"));
        assertTrue(appEx.getMessage().contains("appName"));

        IllegalArgumentException dateEx = assertThrows(IllegalArgumentException.class,
                () -> manage.queryRedisAuditEvents("order-service", "2026-12-10"));
        assertTrue(dateEx.getMessage().contains("yyyyMMdd"));

        ResizeDtpExecutorCommand invalid = ResizeDtpExecutorCommand.builder()
                .appName("order-service")
                .instanceId("order-8081")
                .executorName("orderPool")
                .executorKind("PLATFORM_THREAD_POOL")
                .corePoolSize(16)
                .maximumPoolSize(8)
                .operator("ops")
                .build();
        IllegalArgumentException boundEx = assertThrows(IllegalArgumentException.class,
                () -> manage.resizeExecutor(invalid));
        assertTrue(boundEx.getMessage().contains("corePoolSize"));
    }

    @Test
    void delegatesValidResizeAndVirtualLimitToDomainService() {
        DtpGovernanceDomainService domainService = mock(DtpGovernanceDomainService.class);
        DtpObservabilityManageImpl manage = new DtpObservabilityManageImpl(domainService);
        DtpPublishOutcome expected = DtpPublishOutcome.builder().eventId("evt-1").published(true).subscriberCount(2).targetInstances(1).build();
        when(domainService.publishVirtualLimit("order-service", "order-8081", "vPool", 200, "ops")).thenReturn(expected);

        DtpPublishOutcome result = manage.updateVirtualLimit(UpdateDtpVirtualLimitCommand.builder()
                .appName("order-service")
                .instanceId("order-8081")
                .executorName("vPool")
                .concurrencyLimit(200)
                .operator("ops")
                .build());

        assertSame(expected, result);
        verify(domainService).publishVirtualLimit("order-service", "order-8081", "vPool", 200, "ops");
    }

    @Test
    void defaultsAuditQuerySizeToFiftyAndAllowsLargeSizes() {
        DtpGovernanceDomainService domainService = mock(DtpGovernanceDomainService.class);
        DtpObservabilityManageImpl manage = new DtpObservabilityManageImpl(domainService);

        manage.queryAuditRecords(null);
        verify(domainService).queryAuditRecords(null, null, null, null, 1, 50);

        manage.queryAuditRecords(DtpAuditQuery.builder().page(1).size(1000).build());
        verify(domainService).queryAuditRecords(null, null, null, null, 1, 1000);
    }
}
