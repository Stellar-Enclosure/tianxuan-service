package top.egon.cola.platform.tianxuan.adapter.logs.controller;

import org.junit.jupiter.api.Test;
import top.egon.cola.platform.tianxuan.adapter.logs.pojo.dto.SystemLogContextDTO;
import top.egon.cola.platform.tianxuan.application.logs.manage.SystemLogObservabilityManage;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogFacetSnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogQueryReport;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TianxuanSystemLogControllerTest {

    @Test
    void delegatesFacetsQueryAndContextToManage() {
        SystemLogObservabilityManage manage = mock(SystemLogObservabilityManage.class);
        TianxuanSystemLogController controller = new TianxuanSystemLogController(manage);

        when(manage.getFacets("ziwei-test", null)).thenReturn(SystemLogFacetSnapshot.builder()
                .lokiConnected(true)
                .namespaces(List.of("ziwei-test", "data-test"))
                .build());
        when(manage.queryLogs(any())).thenReturn(SystemLogQueryReport.builder()
                .lokiConnected(true)
                .category("CEPH")
                .returnedCount(8)
                .build());
        when(manage.queryContext(any())).thenReturn(SystemLogQueryReport.builder()
                .lokiConnected(true)
                .category("CONTEXT")
                .returnedCount(25)
                .build());

        SystemLogFacetSnapshot facets = controller.getFacets("ziwei-test", null);
        assertTrue(facets.isLokiConnected());
        assertEquals(List.of("ziwei-test", "data-test"), facets.getNamespaces());

        SystemLogQueryReport report = controller.queryLogs(
                "CEPH", null, null, null, null, null, null, null,
                "storage01", null, "osd", "ERROR", null, null,
                "2026-12-15T06:00:00Z", "2026-12-15T07:00:00Z", 60, 200, "BACKWARD"
        );
        assertEquals("CEPH", report.getCategory());
        assertEquals(8, report.getReturnedCount());

        SystemLogQueryReport context = controller.queryContext(SystemLogContextDTO.builder()
                .anchorTimestampNs("1797316557565589237")
                .windowSeconds(30)
                .limit(100)
                .streamLabels(Map.of("job", "kubernetes-pods", "namespace", "ziwei-test", "pod", "tianxuan-service-1"))
                .build());
        assertEquals(25, context.getReturnedCount());
    }

    @Test
    void rejectsInvalidIsoTimestampParameter() {
        SystemLogObservabilityManage manage = mock(SystemLogObservabilityManage.class);
        TianxuanSystemLogController controller = new TianxuanSystemLogController(manage);

        assertThrows(OrganizationApplicationException.class, () ->
                controller.queryLogs(
                        "PODS", null, null, "ziwei-test", null, null, null, null,
                        null, null, null, null, null, null,
                        "not-an-iso-timestamp", null, 60, 100, "BACKWARD"
                ));
    }
}
