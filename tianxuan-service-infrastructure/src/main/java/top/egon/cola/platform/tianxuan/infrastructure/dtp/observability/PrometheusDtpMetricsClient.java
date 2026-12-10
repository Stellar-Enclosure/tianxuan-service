package top.egon.cola.platform.tianxuan.infrastructure.dtp.observability;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpMetricSeries;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.config.TianxuanDtpProperties;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only Prometheus/Mimir PromQL client using strictly whitelisted DTP metric templates.
 */
@Slf4j
@Component("prometheusDtpMetricsClient")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class PrometheusDtpMetricsClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final Map<String, Duration> ALLOWED_RANGES = Map.of(
            "15m", Duration.ofMinutes(15),
            "1h", Duration.ofHours(1),
            "6h", Duration.ofHours(6),
            "24h", Duration.ofHours(24),
            "7d", Duration.ofDays(7)
    );

    private static final Map<String, String> ALLOWED_STEPS = Map.of(
            "15s", "15s",
            "30s", "30s",
            "60s", "60s",
            "5m", "300s",
            "15m", "900s"
    );

    @Qualifier("tianxuanPrometheusRestClient")
    private final RestClient restClient;

    @Qualifier("tianxuan.dtp-top.egon.cola.platform.tianxuan.infrastructure.dtp.config.TianxuanDtpProperties")
    private final TianxuanDtpProperties properties;

    public List<DtpMetricSeries> queryExecutorMetrics(String appName,
                                                      String instanceId,
                                                      String executorName,
                                                      String range,
                                                      String step) {
        TianxuanDtpProperties.Observability obs = properties.getObservability();
        if (!obs.isPrometheusEnabled() || !StringUtils.hasText(obs.getPrometheusBaseUrl())) {
            return List.of();
        }
        Duration window = ALLOWED_RANGES.getOrDefault(
                StringUtils.hasText(range) ? range : obs.getDefaultRange(),
                Duration.ofHours(1));
        String resolvedStep = ALLOWED_STEPS.getOrDefault(
                StringUtils.hasText(step) ? step : obs.getDefaultStep(),
                "30s");

        Instant end = Instant.now();
        Instant start = end.minus(window);
        String selector = buildLabelSelector(appName, instanceId, executorName);

        Map<String, String> templates = new LinkedHashMap<>();
        templates.put("active_threads", "dtp_executor_active{" + selector + "}");
        templates.put("pool_size", "dtp_executor_pool_size{" + selector + "}");
        templates.put("queue_size", "dtp_executor_queue_size{" + selector + "}");
        templates.put("queue_capacity", "dtp_executor_queue_capacity{" + selector + "}");
        templates.put("task_submitted_rate", "rate(dtp_task_submitted_total{" + selector + "}[1m])");
        templates.put("task_rejected_rate", "rate(dtp_task_rejected_total{" + selector + "}[1m])");
        templates.put("task_failed_rate", "rate(dtp_task_failed_total{" + selector + "}[1m])");
        templates.put("queue_wait_avg_ms",
                "1000 * (rate(dtp_task_queue_wait_seconds_sum{" + selector + "}[1m]) / clamp_min(rate(dtp_task_queue_wait_seconds_count{" + selector + "}[1m]), 1e-9))");
        templates.put("execution_avg_ms",
                "1000 * (rate(dtp_task_execution_seconds_sum{" + selector + "}[1m]) / clamp_min(rate(dtp_task_execution_seconds_count{" + selector + "}[1m]), 1e-9))");
        templates.put("virtual_running", "dtp_executor_virtual_running{" + selector + "}");

        List<DtpMetricSeries> results = new ArrayList<>();
        for (Map.Entry<String, String> entry : templates.entrySet()) {
            results.addAll(executeRangeQuery(entry.getKey(), entry.getValue(), start, end, resolvedStep));
        }
        return results;
    }

    public String buildTraceUrl(String traceId) {
        String template = properties.getObservability().getGrafanaTraceUrlTemplate();
        if (!StringUtils.hasText(traceId) || !StringUtils.hasText(template)) {
            return null;
        }
        return template.replace("{traceId}", traceId);
    }

    private List<DtpMetricSeries> executeRangeQuery(String metricKey,
                                                    String promQl,
                                                    Instant start,
                                                    Instant end,
                                                    String step) {
        try {
            String body = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/api/v1/query_range")
                            .queryParam("query", "{query}")
                            .queryParam("start", "{start}")
                            .queryParam("end", "{end}")
                            .queryParam("step", "{step}")
                            .build(promQl, start.getEpochSecond(), end.getEpochSecond(), step))
                    .retrieve()
                    .body(String.class);
            return parseMatrixResponse(metricKey, promQl, body);
        } catch (Exception e) {
            log.warn("查询 Prometheus DTP 指标失败 metric={} cause={}", metricKey, e.getClass().getSimpleName());
            return List.of();
        }
    }

    static List<DtpMetricSeries> parseMatrixResponse(String metricKey, String metricName, String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            JsonNode root = JSON.readTree(json);
            if (!"success".equals(root.path("status").asText())) {
                return List.of();
            }
            JsonNode results = root.path("data").path("result");
            if (!results.isArray()) {
                return List.of();
            }
            List<DtpMetricSeries> seriesList = new ArrayList<>();
            for (JsonNode item : results) {
                Map<String, String> labels = new LinkedHashMap<>();
                JsonNode metricNode = item.path("metric");
                metricNode.fields().forEachRemaining(f -> labels.put(f.getKey(), f.getValue().asText()));
                List<DtpMetricSeries.DtpMetricPoint> points = new ArrayList<>();
                JsonNode values = item.path("values");
                if (values.isArray()) {
                    for (JsonNode pair : values) {
                        if (pair.isArray() && pair.size() >= 2) {
                            long epochSec = (long) pair.get(0).asDouble();
                            double val = Double.parseDouble(pair.get(1).asText());
                            if (!Double.isNaN(val) && !Double.isInfinite(val)) {
                                points.add(new DtpMetricSeries.DtpMetricPoint(Instant.ofEpochSecond(epochSec), val));
                            }
                        }
                    }
                }
                seriesList.add(DtpMetricSeries.builder()
                        .metricKey(metricKey)
                        .metricName(labels.getOrDefault("__name__", metricName))
                        .labels(labels)
                        .points(points)
                        .build());
            }
            return seriesList;
        } catch (Exception e) {
            log.warn("解析 Prometheus 响应失败 metric={} cause={}", metricKey, e.getClass().getSimpleName());
            return List.of();
        }
    }

    static String buildLabelSelector(String appName, String instanceId, String executorName) {
        StringBuilder sb = new StringBuilder();
        sb.append("appName=\"").append(escapeLabel(appName)).append('"');
        if (StringUtils.hasText(instanceId)) {
            sb.append(",instanceId=\"").append(escapeLabel(instanceId)).append('"');
        }
        sb.append(",executorName=\"").append(escapeLabel(executorName)).append('"');
        return sb.toString();
    }

    private static String escapeLabel(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "");
    }
}
