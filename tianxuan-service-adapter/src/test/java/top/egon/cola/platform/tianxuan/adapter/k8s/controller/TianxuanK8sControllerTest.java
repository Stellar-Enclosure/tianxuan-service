package top.egon.cola.platform.tianxuan.adapter.k8s.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import top.egon.cola.platform.tianxuan.application.k8s.manage.K8sObservabilityManage;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOperationOutcome;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOverviewReport;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TianxuanK8sControllerTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void restartAndCronJobTriggerUseAuthenticatedOperator() {
        K8sObservabilityManage manage = mock(K8sObservabilityManage.class);
        TianxuanK8sController controller = new TianxuanK8sController(manage);
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("stellar-tester", "n/a", "SCOPE_tianxuan-service:k8s:ops"));

        when(manage.restartWorkload("ziwei-test", "Deployment", "tianshu-observer", "stellar-tester"))
                .thenReturn(K8sOperationOutcome.builder().success(true).operationType("K8S_ROLLOUT_RESTART").build());
        when(manage.triggerCronJob("ziwei-test", "stellar-jwks-projection-renewer", "stellar-tester"))
                .thenReturn(K8sOperationOutcome.builder().success(true).operationType("K8S_TRIGGER_CRONJOB").build());

        K8sOperationOutcome restart = controller.restartWorkload("ziwei-test", "Deployment", "tianshu-observer");
        K8sOperationOutcome trigger = controller.triggerCronJob("ziwei-test", "stellar-jwks-projection-renewer");

        assertTrue(restart.isSuccess());
        assertTrue(trigger.isSuccess());
        verify(manage).restartWorkload("ziwei-test", "Deployment", "tianshu-observer", "stellar-tester");
        verify(manage).triggerCronJob("ziwei-test", "stellar-jwks-projection-renewer", "stellar-tester");
    }

    @Test
    void returnsOverviewAndNotFoundWhenWorkloadDetailAbsent() {
        K8sObservabilityManage manage = mock(K8sObservabilityManage.class);
        TianxuanK8sController controller = new TianxuanK8sController(manage);
        when(manage.listNamespaces()).thenReturn(List.of("ziwei-test", "data-test"));
        when(manage.getOverviewReport("ziwei-test")).thenReturn(K8sOverviewReport.builder().connected(true).totalPods(12).build());
        when(manage.getWorkloadDetail("ziwei-test", "Deployment", "missing")).thenReturn(Optional.empty());

        assertEquals(List.of("ziwei-test", "data-test"), controller.listNamespaces());
        assertEquals(12, controller.getOverview("ziwei-test").getTotalPods());
        assertEquals(HttpStatus.NOT_FOUND, controller.getWorkloadDetail("ziwei-test", "Deployment", "missing").getStatusCode());
    }
}
