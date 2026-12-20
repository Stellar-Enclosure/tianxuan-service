package top.egon.cola.platform.tianxuan.adapter.dtp.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestParam;
import top.egon.cola.platform.tianxuan.adapter.dtp.pojo.dto.ResizeDtpExecutorDTO;
import top.egon.cola.platform.tianxuan.application.dtp.manage.DtpObservabilityManage;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.command.ResizeDtpExecutorCommand;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpExecutorSnapshot;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpPublishOutcome;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TianxuanDtpControllerTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void resizeUsesAuthenticatedPrincipalAsOperator() {
        DtpObservabilityManage manage = mock(DtpObservabilityManage.class);
        TianxuanDtpController controller = new TianxuanDtpController(manage);
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("sre-admin", "n/a", "SCOPE_tianxuan-service:dtp:resize"));
        when(manage.resizeExecutor(any())).thenReturn(DtpPublishOutcome.builder().eventId("e1").published(true).subscriberCount(1).targetInstances(1).build());

        ResizeDtpExecutorDTO dto = ResizeDtpExecutorDTO.builder()
                .executorKind("PLATFORM_THREAD_POOL")
                .corePoolSize(4)
                .maximumPoolSize(16)
                .operator("spoofed-operator")
                .build();

        DtpPublishOutcome outcome = controller.resizeExecutor("order-service", "order-8081", "orderPool", dto);

        assertTrue(outcome.isPublished());
        ArgumentCaptor<ResizeDtpExecutorCommand> captor = ArgumentCaptor.forClass(ResizeDtpExecutorCommand.class);
        verify(manage).resizeExecutor(captor.capture());
        assertEquals("sre-admin", captor.getValue().getOperator());
    }

    @Test
    void returnsNotFoundWhenExecutorSnapshotMissing() {
        DtpObservabilityManage manage = mock(DtpObservabilityManage.class);
        TianxuanDtpController controller = new TianxuanDtpController(manage);
        when(manage.getExecutor("order-service", "order-8081", "missing")).thenReturn(Optional.empty());
        when(manage.listApps()).thenReturn(Set.of("order-service"));

        ResponseEntity<DtpExecutorSnapshot> response = controller.getExecutor("order-service", "order-8081", "missing");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals(Set.of("order-service"), controller.listApps());
    }

    @Test
    void auditEventsDefaultToFiftyAndPassThroughLargeSize() throws Exception {
        var method = TianxuanDtpController.class.getMethod(
                "queryAuditEvents", String.class, String.class, String.class, String.class, int.class, int.class);
        var sizeParam = method.getParameters()[5].getAnnotation(RequestParam.class);
        assertEquals("50", sizeParam.defaultValue());

        DtpObservabilityManage manage = mock(DtpObservabilityManage.class);
        TianxuanDtpController controller = new TianxuanDtpController(manage);
        controller.queryAuditEvents(null, null, null, null, 1, 1000);
        verify(manage).queryAuditRecords(org.mockito.ArgumentMatchers.argThat(q -> q.getPage() == 1 && q.getSize() == 1000));
    }
}
