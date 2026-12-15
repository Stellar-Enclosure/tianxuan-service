package top.egon.cola.platform.tianxuan.infrastructure.logs.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogEntrySnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogSearchCriteria;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogVolumeBucket;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LokiLogParserAndQueryBuilderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void parsesStellarLogbackTextWithTraceContextAndStackTrace() {
        String raw = "2026-12-15T06:35:57.565Z ERROR 1 [tomcat-handler-4] o.s.w.s.DispatcherServlet "
                + "traceId=6b9f1a2c3d4e5f60 spanId=9a8b7c6d requestId=req-101 tenantId=1 userId=admin entId=10  : "
                + "Failed to dispatch HTTP request\n"
                + "\tat top.egon.Example.run(Example.java:42)\n"
                + "Caused by: java.lang.IllegalStateException: downstream timeout";

        SystemLogEntrySnapshot entry = LokiLogLineParser.parseEntry(
                "PODS",
                Map.of("job", "kubernetes-pods", "namespace", "ziwei-test", "pod", "tianxuan-service-abc", "container", "application"),
                "1797316557565589237",
                raw
        );

        assertEquals("ERROR", entry.getLevel());
        assertEquals("PODS", entry.getCategory());
        assertEquals("ziwei-test / tianxuan-service-abc", entry.getSourceLabel());
        assertEquals("6b9f1a2c3d4e5f60", entry.getTraceId());
        assertEquals("9a8b7c6d", entry.getSpanId());
        assertEquals("req-101", entry.getRequestId());
        assertEquals("1", entry.getTenantId());
        assertEquals("o.s.w.s.DispatcherServlet", entry.getLogger());
        assertEquals("tomcat-handler-4", entry.getThread());
        assertEquals("Failed to dispatch HTTP request", entry.getMessage());
        assertNotNull(entry.getStackTrace());
        assertTrue(entry.getStackTrace().contains("Example.java:42"));
    }

    @Test
    void parsesJsonAndInfersNginxStatusAndCephCategory() {
        String jsonLine = "{\"level\":\"warn\",\"trace_id\":\"tr-888\",\"component\":\"gitlab-sidekiq\",\"msg\":\"Job retry scheduled\"}";
        SystemLogEntrySnapshot gitlabEntry = LokiLogLineParser.parseEntry(
                "PLATFORM",
                Map.of("origin", "host", "host", "gitlab", "service", "gitlab-sidekiq", "source", "service-file"),
                "1797316557000000000",
                jsonLine
        );
        assertEquals("WARN", gitlabEntry.getLevel());
        assertEquals("PLATFORM", gitlabEntry.getCategory());
        assertEquals("tr-888", gitlabEntry.getTraceId());
        assertEquals("Job retry scheduled", gitlabEntry.getMessage());

        String nginx502 = "172.22.92.15 - - [15/Dec/2026:07:00:00 +0000] \"GET /api/v1/test HTTP/1.1\" 502 157 \"-\" \"Mozilla/5.0\"";
        SystemLogEntrySnapshot nginxEntry = LokiLogLineParser.parseEntry(
                "PLATFORM",
                Map.of("origin", "host", "host", "prodpve92", "service", "pve-nginx-access", "detected_level", "unknown"),
                "1797316558000000000",
                nginx502
        );
        assertEquals("ERROR", nginxEntry.getLevel());
        assertEquals("prodpve92 / pve-nginx-access", nginxEntry.getSourceLabel());

        SystemLogEntrySnapshot cephEntry = LokiLogLineParser.parseEntry(
                "CEPH",
                Map.of("job", "storage-journal", "node", "storage01", "ceph_daemon", "osd"),
                "1797316559000000000",
                "osd.0 pg 3.1a scrub ok"
        );
        assertEquals("CEPH", cephEntry.getCategory());
        assertEquals("storage01 / ceph-osd", cephEntry.getSourceLabel());
    }

    @Test
    void buildsSafeLogQlAcrossAllFourDomainsAndRejectsInjection() {
        List<String> podsQl = LokiQueryBuilder.buildLogQlQueries(SystemLogSearchCriteria.builder()
                .category("PODS")
                .namespace("ziwei-test")
                .pod("tianxuan-service")
                .traceId("abc123def456")
                .level("ERROR")
                .keyword("NullPointer")
                .build());
        assertEquals(1, podsQl.size());
        assertTrue(podsQl.getFirst().contains("job=\"kubernetes-pods\""));
        assertTrue(podsQl.getFirst().contains("namespace=\"ziwei-test\""));
        assertTrue(podsQl.getFirst().contains("pod=~\"tianxuan-service.*\""));
        assertTrue(podsQl.getFirst().contains("|= \"abc123def456\""));
        assertTrue(podsQl.getFirst().contains("detected_level=~\"error|critical|fatal\""));

        List<String> cephQl = LokiQueryBuilder.buildLogQlQueries(SystemLogSearchCriteria.builder()
                .category("CEPH")
                .node("storage02")
                .cephDaemon("mon")
                .build());
        assertEquals(List.of("{job=\"storage-journal\", node=\"storage02\", ceph_daemon=\"mon\"}"), cephQl);

        List<String> osAllKernel = LokiQueryBuilder.buildLogQlQueries(SystemLogSearchCriteria.builder()
                .category("OS")
                .unit("kernel")
                .build());
        assertEquals(2, osAllKernel.size());

        List<String> platformAll = LokiQueryBuilder.buildLogQlQueries(SystemLogSearchCriteria.builder()
                .category("PLATFORM")
                .build());
        assertEquals(2, platformAll.size());

        assertThrows(OrganizationApplicationException.class, () ->
                LokiQueryBuilder.buildLogQlQueries(SystemLogSearchCriteria.builder()
                        .category("PODS")
                        .namespace("ziwei-test\"}")
                        .build()));
    }

    @Test
    void parsesAndMergesHistogramMatrixBuckets() throws Exception {
        String matrixJson = """
                [
                  {
                    "metric": {"detected_level": "info"},
                    "values": [[1797316500, "18"], [1797316560, "24"]]
                  },
                  {
                    "metric": {"detected_level": "error"},
                    "values": [[1797316500, "2"], [1797316560, "5"]]
                  }
                ]
                """;
        var parsed = LokiHttpApiClient.parseHistogramMatrix(MAPPER.readTree(matrixJson));
        List<SystemLogVolumeBucket> buckets = LokiHttpApiClient.mergeAndFinalizeBuckets(
                List.of(parsed),
                Instant.ofEpochSecond(1797316500L),
                Instant.ofEpochSecond(1797316560L),
                60
        );
        assertEquals(2, buckets.size());
        assertEquals(20L, buckets.get(0).getTotalCount());
        assertEquals(2L, buckets.get(0).getErrorCount());
        assertEquals(29L, buckets.get(1).getTotalCount());
        assertEquals(5L, buckets.get(1).getErrorCount());
    }
}
