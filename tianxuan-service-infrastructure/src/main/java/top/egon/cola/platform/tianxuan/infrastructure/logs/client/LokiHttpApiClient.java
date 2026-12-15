package top.egon.cola.platform.tianxuan.infrastructure.logs.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogEntrySnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogVolumeBucket;
import top.egon.cola.platform.tianxuan.infrastructure.logs.config.TianxuanLokiProperties;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Low-level HTTP client querying Grafana Loki 3.7 HTTP API with bounded timeouts and structured stream parsing.
 */
@Slf4j
public class LokiHttpApiClient {

    private final TianxuanLokiProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public LokiHttpApiClient(TianxuanLokiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        Duration connectTimeout = properties.getConnectTimeout() != null
                ? properties.getConnectTimeout()
                : Duration.ofSeconds(2);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();
    }

    public boolean isConfigured() {
        return properties.isLokiEnabled() && StringUtils.hasText(properties.getLokiBaseUrl());
    }

    public List<String> fetchLabelValues(String labelName, String optionalLogQlSelector, Instant start, Instant end) {
        if (!isConfigured()) {
            return List.of();
        }
        Map<String, String> params = new LinkedHashMap<>();
        if (StringUtils.hasText(optionalLogQlSelector)) {
            params.put("query", optionalLogQlSelector);
        }
        if (start != null) {
            params.put("start", toEpochNsString(start));
        }
        if (end != null) {
            params.put("end", toEpochNsString(end));
        }
        String path = "/loki/api/v1/label/" + encode(labelName) + "/values";
        JsonNode root = executeGetJson(path, params);
        if (root == null || !"success".equals(root.path("status").asText())) {
            return List.of();
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : data) {
            String text = item.asText();
            if (StringUtils.hasText(text)) {
                values.add(text.trim());
            }
        }
        return values;
    }

    public StreamBatchResult queryStreams(String category,
                                          String logQl,
                                          Instant start,
                                          Instant end,
                                          int limit,
                                          String direction) {
        if (!isConfigured()) {
            return new StreamBatchResult(false, "Loki 日志网关未启用", List.of());
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("query", logQl);
        params.put("start", toEpochNsString(start));
        params.put("end", toEpochNsString(end));
        params.put("limit", Integer.toString(limit));
        params.put("direction", "FORWARD".equalsIgnoreCase(direction) ? "forward" : "backward");

        try {
            JsonNode root = executeGetJsonStrict("/loki/api/v1/query_range", params);
            if (!"success".equals(root.path("status").asText())) {
                return new StreamBatchResult(false, "Loki 返回非成功状态", List.of());
            }
            List<SystemLogEntrySnapshot> entries = parseStreamEntries(category, root.path("data").path("result"));
            return new StreamBatchResult(true, "Grafana Loki 统一日志存储已连接", entries);
        } catch (Exception ex) {
            log.warn("查询 Loki 日志流失败 category={} cause={}", category, ex.getMessage());
            return new StreamBatchResult(false, "Loki 查询暂不可用: " + ex.getMessage(), List.of());
        }
    }

    public Map<Long, BucketAccumulator> queryVolumeHistogram(String streamAndFilterLogQl,
                                                             Instant start,
                                                             Instant end,
                                                             int stepSeconds) {
        if (!isConfigured()) {
            return Map.of();
        }
        String metricQl = LokiQueryBuilder.buildHistogramMetricQl(streamAndFilterLogQl, stepSeconds);
        Map<String, String> params = new LinkedHashMap<>();
        params.put("query", metricQl);
        params.put("start", toEpochNsString(start));
        params.put("end", toEpochNsString(end));
        params.put("step", Integer.toString(stepSeconds));

        JsonNode root = executeGetJson("/loki/api/v1/query_range", params);
        if (root == null || !"success".equals(root.path("status").asText())) {
            return Map.of();
        }
        return parseHistogramMatrix(root.path("data").path("result"));
    }

    List<SystemLogEntrySnapshot> parseStreamEntries(String category, JsonNode resultArray) {
        if (resultArray == null || !resultArray.isArray()) {
            return List.of();
        }
        List<SystemLogEntrySnapshot> parsed = new ArrayList<>();
        for (JsonNode streamNode : resultArray) {
            Map<String, String> labels = new LinkedHashMap<>();
            JsonNode streamLabels = streamNode.path("stream");
            if (streamLabels.isObject()) {
                streamLabels.fields().forEachRemaining(field -> labels.put(field.getKey(), field.getValue().asText()));
            }
            JsonNode valuesNode = streamNode.path("values");
            if (valuesNode.isArray()) {
                for (JsonNode tuple : valuesNode) {
                    if (tuple.isArray() && tuple.size() >= 2) {
                        String tsNs = tuple.get(0).asText();
                        String rawLine = tuple.get(1).asText();
                        parsed.add(LokiLogLineParser.parseEntry(category, labels, tsNs, rawLine));
                    }
                }
            }
        }
        return parsed;
    }

    static Map<Long, BucketAccumulator> parseHistogramMatrix(JsonNode resultArray) {
        Map<Long, BucketAccumulator> buckets = new TreeMap<>();
        if (resultArray == null || !resultArray.isArray()) {
            return buckets;
        }
        for (JsonNode series : resultArray) {
            String detectedLevel = series.path("metric").path("detected_level").asText("unknown")
                    .toLowerCase(Locale.ROOT);
            JsonNode values = series.path("values");
            if (!values.isArray()) {
                continue;
            }
            for (JsonNode pair : values) {
                if (!pair.isArray() || pair.size() < 2) {
                    continue;
                }
                long epochSec = (long) pair.get(0).asDouble();
                long count = Math.round(Double.parseDouble(pair.get(1).asText("0")));
                if (count <= 0L) {
                    buckets.computeIfAbsent(epochSec, BucketAccumulator::new);
                    continue;
                }
                BucketAccumulator acc = buckets.computeIfAbsent(epochSec, BucketAccumulator::new);
                acc.total += count;
                if (detectedLevel.startsWith("err") || detectedLevel.startsWith("crit") || "fatal".equals(detectedLevel)) {
                    acc.errors += count;
                } else if (detectedLevel.startsWith("warn")) {
                    acc.warns += count;
                }
            }
        }
        return buckets;
    }

    public static List<SystemLogVolumeBucket> mergeAndFinalizeBuckets(List<Map<Long, BucketAccumulator>> maps,
                                                                      Instant start,
                                                                      Instant end,
                                                                      int stepSeconds) {
        Map<Long, BucketAccumulator> merged = new TreeMap<>();
        long step = Math.max(15L, stepSeconds);
        long alignedStart = (start.getEpochSecond() / step) * step;
        long endSec = end.getEpochSecond();
        for (long t = alignedStart; t <= endSec; t += step) {
            merged.put(t, new BucketAccumulator(t));
        }
        for (Map<Long, BucketAccumulator> map : maps) {
            for (BucketAccumulator item : map.values()) {
                long slot = (item.epochSecond / step) * step;
                BucketAccumulator target = merged.computeIfAbsent(slot, BucketAccumulator::new);
                target.total += item.total;
                target.errors += item.errors;
                target.warns += item.warns;
            }
        }
        return merged.values().stream()
                .sorted(Comparator.comparingLong(a -> a.epochSecond))
                .map(a -> SystemLogVolumeBucket.builder()
                        .bucketStart(Instant.ofEpochSecond(a.epochSecond))
                        .totalCount(a.total)
                        .errorCount(a.errors)
                        .warnCount(a.warns)
                        .build())
                .toList();
    }

    private JsonNode executeGetJson(String path, Map<String, String> queryParams) {
        try {
            return executeGetJsonStrict(path, queryParams);
        } catch (Exception ex) {
            log.debug("Loki GET 请求未成功 path={} reason={}", path, ex.getMessage());
            return null;
        }
    }

    private JsonNode executeGetJsonStrict(String path, Map<String, String> queryParams) throws Exception {
        String base = properties.getLokiBaseUrl().replaceAll("/+$", "");
        StringBuilder url = new StringBuilder(base).append(path);
        if (queryParams != null && !queryParams.isEmpty()) {
            url.append('?');
            boolean first = true;
            for (Map.Entry<String, String> entry : queryParams.entrySet()) {
                if (!first) {
                    url.append('&');
                }
                first = false;
                url.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
            }
        }
        Duration timeout = properties.getQueryTimeout() != null ? properties.getQueryTimeout() : Duration.ofSeconds(8);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url.toString()))
                .timeout(timeout)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            String snippet = resp.body() == null ? "" : resp.body().strip();
            if (snippet.length() > 180) {
                snippet = snippet.substring(0, 180);
            }
            throw new IllegalStateException("HTTP " + resp.statusCode() + (snippet.isEmpty() ? "" : ": " + snippet));
        }
        return objectMapper.readTree(resp.body());
    }

    public static String toEpochNsString(Instant instant) {
        long sec = instant.getEpochSecond();
        int nano = instant.getNano();
        long totalNs = Math.addExact(Math.multiplyExact(sec, 1_000_000_000L), nano);
        return Long.toString(totalNs);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    public record StreamBatchResult(
            boolean connected,
            String statusMessage,
            List<SystemLogEntrySnapshot> entries) {
    }

    public static final class BucketAccumulator {
        final long epochSecond;
        long total;
        long errors;
        long warns;

        BucketAccumulator(long epochSecond) {
            this.epochSecond = epochSecond;
        }
    }
}
