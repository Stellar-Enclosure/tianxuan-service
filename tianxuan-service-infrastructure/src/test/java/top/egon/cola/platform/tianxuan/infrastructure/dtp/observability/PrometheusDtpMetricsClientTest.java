package top.egon.cola.platform.tianxuan.infrastructure.dtp.observability;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpMetricSeries;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.config.TianxuanDtpProperties;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PrometheusDtpMetricsClientTest {

    @Test
    void parsesPrometheusMatrixResponseIntoSeriesPoints() {
        String json = """
                {
                  "status": "success",
                  "data": {
                    "resultType": "matrix",
                    "result": [
                      {
                        "metric": {
                          "__name__": "dtp_executor_active",
                          "appName": "order-service",
                          "instanceId": "order-8081",
                          "executorName": "orderPool"
                        },
                        "values": [
                          [1733800000, "3"],
                          [1733800030, "5.5"],
                          [1733800060, "NaN"]
                        ]
                      }
                    ]
                  }
                }
                """;

        List<DtpMetricSeries> series = PrometheusDtpMetricsClient.parseMatrixResponse(
                "active_threads", "dtp_executor_active", json);

        assertThat(series).hasSize(1);
        assertThat(series.get(0).getMetricKey()).isEqualTo("active_threads");
        assertThat(series.get(0).getLabels()).containsEntry("appName", "order-service");
        assertThat(series.get(0).getPoints()).containsExactly(
                new DtpMetricSeries.DtpMetricPoint(Instant.ofEpochSecond(1733800000), 3.0),
                new DtpMetricSeries.DtpMetricPoint(Instant.ofEpochSecond(1733800030), 5.5)
        );
    }

    @Test
    void escapesPromQlLabelValuesAndBuildsGrafanaTraceUrl() {
        String selector = PrometheusDtpMetricsClient.buildLabelSelector("order\"svc", "inst\\1", "pool");
        assertThat(selector).isEqualTo("appName=\"order\\\"svc\",instanceId=\"inst\\\\1\",executorName=\"pool\"");

        TianxuanDtpProperties props = new TianxuanDtpProperties();
        props.getObservability().setGrafanaTraceUrlTemplate("https://grafana.internal/explore?traceId={traceId}");
        PrometheusDtpMetricsClient client = new PrometheusDtpMetricsClient(RestClient.create(), props);

        assertThat(client.buildTraceUrl("abc123")).isEqualTo("https://grafana.internal/explore?traceId=abc123");
        assertThat(client.queryExecutorMetrics("order-service", null, "pool", "1h", "30s")).isEmpty();
    }
}
