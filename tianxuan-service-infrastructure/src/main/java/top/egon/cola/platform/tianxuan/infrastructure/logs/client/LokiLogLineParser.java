package top.egon.cola.platform.tianxuan.infrastructure.logs.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.util.StringUtils;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogEntrySnapshot;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses heterogeneous runtime log lines (Stellar Spring Boot Logback, JSON structured logs,
 * Nginx access/error logs, Ceph systemd daemons, Rocky Linux 10 & PVE journal/kernel lines).
 */
public final class LokiLogLineParser {

    private static final ObjectMapper JSON = new ObjectMapper();

    /**
     * Matches Stellar Enclosure standard Spring Boot Logback pattern:
     * 2026-12-15T06:35:57.565Z INFO  1 [tomcat-handler-0] o.s.w.s.DispatcherServlet traceId=abc spanId=def requestId=r1 tenantId=1 userId=u1 entId=e1  : Message
     */
    private static final Pattern STELLAR_LOGBACK_PATTERN = Pattern.compile(
            "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?Z\\s+"
                    + "(?<level>TRACE|DEBUG|INFO|WARN|WARNING|ERROR|FATAL)\\s+\\d+\\s+"
                    + "\\[(?<thread>[^\\]]+)]\\s+(?<logger>\\S+)\\s+"
                    + "(?<mdc>(?:\\w+=\\S*\\s+)*):\\s?(?<message>[\\s\\S]*)$"
    );

    private static final Pattern GENERIC_JAVA_PATTERN = Pattern.compile(
            "^\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d+)?(?:Z|[+-]\\d{2}:?\\d{2})?\\s+"
                    + "(?<level>TRACE|DEBUG|INFO|WARN|WARNING|ERROR|FATAL)\\b[^:]*:\\s?(?<message>[\\s\\S]*)$"
    );

    private static final Pattern MDC_KV_PATTERN = Pattern.compile("(?<key>traceId|spanId|requestId|tenantId|userId|entId)=(?<val>\\S+)");

    private static final Pattern NGINX_ACCESS_STATUS_PATTERN = Pattern.compile("\"\\s+(?<status>[1-5]\\d{2})\\s+(?:\\d+|-)");

    private static final Pattern ERROR_HINT_PATTERN = Pattern.compile(
            "(?i)\\b(error|err|fatal|crit|critical|emerg|alert|segfault|oom-killer|out of memory|exception|panic)\\b|\\[error]|\\[crit]");

    private static final Pattern WARN_HINT_PATTERN = Pattern.compile(
            "(?i)\\b(warn|warning|wrn|deprecated)\\b|\\[warn]");

    private LokiLogLineParser() {
    }

    public static SystemLogEntrySnapshot parseEntry(String fallbackCategory,
                                                    Map<String, String> streamLabels,
                                                    String timestampNs,
                                                    String rawLine) {
        Map<String, String> cleanLabels = streamLabels == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(streamLabels));
        Instant timestamp = parseTimestampNs(timestampNs);
        String line = rawLine == null ? "" : rawLine;
        String category = inferCategory(fallbackCategory, cleanLabels);
        String sourceLabel = buildSourceLabel(category, cleanLabels);

        String level = normalizeLevel(firstNonBlank(
                cleanLabels.get("level"),
                cleanLabels.get("detected_level")
        ));
        String traceId = blankToNull(cleanLabels.get("trace_id"));
        String spanId = blankToNull(cleanLabels.get("span_id"));
        String requestId = null;
        String tenantId = null;
        String logger = null;
        String thread = null;
        String message = line;
        String stackTrace = null;

        Matcher stellarMatcher = STELLAR_LOGBACK_PATTERN.matcher(line);
        if (stellarMatcher.matches()) {
            level = normalizeLevel(stellarMatcher.group("level"));
            thread = blankToNull(stellarMatcher.group("thread"));
            logger = blankToNull(stellarMatcher.group("logger"));
            String mdcBlock = stellarMatcher.group("mdc");
            if (StringUtils.hasText(mdcBlock)) {
                Matcher kv = MDC_KV_PATTERN.matcher(mdcBlock);
                while (kv.find()) {
                    String k = kv.group("key");
                    String v = blankToNull(kv.group("val"));
                    if (v != null) {
                        switch (k) {
                            case "traceId" -> traceId = v;
                            case "spanId" -> spanId = v;
                            case "requestId" -> requestId = v;
                            case "tenantId" -> tenantId = v;
                            default -> {
                            }
                        }
                    }
                }
            }
            SplitMessage split = splitInlineStackTrace(stellarMatcher.group("message"));
            message = split.summary();
            stackTrace = split.stackTrace();
        } else if (looksLikeJsonObject(line)) {
            ParsedJsonFields jsonFields = tryParseJsonLine(line);
            if (jsonFields != null) {
                if (jsonFields.level() != null) {
                    level = normalizeLevel(jsonFields.level());
                }
                if (jsonFields.traceId() != null) {
                    traceId = jsonFields.traceId();
                }
                if (jsonFields.spanId() != null) {
                    spanId = jsonFields.spanId();
                }
                if (jsonFields.requestId() != null) {
                    requestId = jsonFields.requestId();
                }
                if (jsonFields.tenantId() != null) {
                    tenantId = jsonFields.tenantId();
                }
                logger = jsonFields.logger();
                thread = jsonFields.thread();
                if (StringUtils.hasText(jsonFields.message())) {
                    message = jsonFields.message();
                }
                stackTrace = jsonFields.stackTrace();
            }
        } else {
            Matcher genericJava = GENERIC_JAVA_PATTERN.matcher(line);
            if (genericJava.matches()) {
                level = normalizeLevel(genericJava.group("level"));
                SplitMessage split = splitInlineStackTrace(genericJava.group("message"));
                message = split.summary();
                stackTrace = split.stackTrace();
            } else {
                SplitMessage split = splitInlineStackTrace(line);
                message = split.summary();
                stackTrace = split.stackTrace();
            }
        }

        if ("UNKNOWN".equals(level)) {
            level = inferLevelFromContent(line, cleanLabels);
        }

        return SystemLogEntrySnapshot.builder()
                .timestampNs(timestampNs)
                .timestamp(timestamp)
                .level(level)
                .category(category)
                .sourceLabel(sourceLabel)
                .message(message)
                .rawLine(line)
                .traceId(traceId)
                .spanId(spanId)
                .requestId(requestId)
                .tenantId(tenantId)
                .logger(logger)
                .thread(thread)
                .stackTrace(stackTrace)
                .labels(cleanLabels)
                .build();
    }

    public static Instant parseTimestampNs(String timestampNs) {
        if (!StringUtils.hasText(timestampNs)) {
            return Instant.now();
        }
        try {
            long ns = Long.parseLong(timestampNs.trim());
            long seconds = Math.floorDiv(ns, 1_000_000_000L);
            long nanoAdjustment = Math.floorMod(ns, 1_000_000_000L);
            return Instant.ofEpochSecond(seconds, nanoAdjustment);
        } catch (NumberFormatException ex) {
            return Instant.now();
        }
    }

    static String inferCategory(String fallbackCategory, Map<String, String> labels) {
        String job = labels.getOrDefault("job", "");
        String origin = labels.getOrDefault("origin", "");
        String source = labels.getOrDefault("source", "");
        String service = labels.getOrDefault("service", "");
        String namespace = labels.getOrDefault("namespace", "");

        if ("storage-journal".equals(job) || labels.containsKey("ceph_daemon")) {
            return "CEPH";
        }
        if ("node-journal".equals(job) || "k8s-node".equals(origin)) {
            return "OS";
        }
        if ("host".equals(origin)) {
            if ("service-file".equals(source)
                    || service.startsWith("gitlab-")
                    || service.startsWith("harbor-")
                    || "nexus.service".equals(service)
                    || "nginx.service".equals(service)
                    || service.startsWith("pve-nginx-")) {
                return "PLATFORM";
            }
            return "OS";
        }
        if ("kubernetes-pods".equals(job)) {
            if ("PLATFORM".equalsIgnoreCase(fallbackCategory)
                    || "data-test".equals(namespace)
                    || "data-prod".equals(namespace)
                    || "argocd".equals(namespace)
                    || "observability".equals(namespace)
                    || "platform-access".equals(namespace)) {
                return "PLATFORM".equalsIgnoreCase(fallbackCategory) ? "PLATFORM" : "PODS";
            }
            return "PODS";
        }
        return StringUtils.hasText(fallbackCategory) ? fallbackCategory.toUpperCase(Locale.ROOT) : "PODS";
    }

    static String buildSourceLabel(String category, Map<String, String> labels) {
        return switch (category) {
            case "CEPH" -> {
                String node = labels.getOrDefault("node", "storage");
                String daemon = labels.getOrDefault("ceph_daemon", labels.getOrDefault("unit", "ceph"));
                yield node + " / ceph-" + daemon;
            }
            case "OS" -> {
                String hostOrNode = firstNonBlank(labels.get("node"), labels.get("host"), "host");
                String unitOrSvc = firstNonBlank(labels.get("unit"), labels.get("service"), "journal");
                yield hostOrNode + " / " + unitOrSvc;
            }
            case "PLATFORM" -> {
                if (labels.containsKey("host")) {
                    yield labels.get("host") + " / " + labels.getOrDefault("service", "service");
                }
                String ns = labels.getOrDefault("namespace", "cluster");
                String pod = labels.getOrDefault("pod", "pod");
                yield ns + " / " + pod;
            }
            default -> {
                String ns = labels.getOrDefault("namespace", "k8s");
                String pod = labels.getOrDefault("pod", "pod");
                String container = labels.get("container");
                yield StringUtils.hasText(container) && !"application".equals(container)
                        ? ns + " / " + pod + " (" + container + ")"
                        : ns + " / " + pod;
            }
        };
    }

    static String normalizeLevel(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "UNKNOWN";
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "ERROR", "ERR", "FATAL", "CRIT", "CRITICAL", "ALERT", "EMERG", "PANIC" -> "ERROR";
            case "WARN", "WARNING", "WRN" -> "WARN";
            case "INFO", "INF", "NOTICE" -> "INFO";
            case "DEBUG", "DBG" -> "DEBUG";
            case "TRACE" -> "TRACE";
            default -> "UNKNOWN";
        };
    }

    private static String inferLevelFromContent(String line, Map<String, String> labels) {
        if (!StringUtils.hasText(line)) {
            return "INFO";
        }
        String service = labels.getOrDefault("service", "");
        String container = labels.getOrDefault("container", "");
        if (service.contains("nginx") || container.contains("nginx") || container.contains("web")) {
            Matcher statusMatcher = NGINX_ACCESS_STATUS_PATTERN.matcher(line);
            if (statusMatcher.find()) {
                int code = Integer.parseInt(statusMatcher.group("status"));
                if (code >= 500) {
                    return "ERROR";
                }
                if (code >= 400) {
                    return "WARN";
                }
                return "INFO";
            }
        }
        if (line.startsWith("\tat ") || line.startsWith("\t... ") || line.startsWith("Caused by:")) {
            return "ERROR";
        }
        if (ERROR_HINT_PATTERN.matcher(line).find()) {
            return "ERROR";
        }
        if (WARN_HINT_PATTERN.matcher(line).find()) {
            return "WARN";
        }
        return "INFO";
    }

    private static SplitMessage splitInlineStackTrace(String text) {
        if (text == null) {
            return new SplitMessage("", null);
        }
        int newline = text.indexOf('\n');
        if (newline < 0) {
            return new SplitMessage(text, null);
        }
        String firstLine = text.substring(0, newline).trim();
        String rest = text.substring(newline + 1).stripTrailing();
        if (rest.contains("\tat ") || rest.contains("Caused by:") || rest.contains("Exception") || rest.contains("Error")) {
            return new SplitMessage(firstLine, rest);
        }
        return new SplitMessage(text, null);
    }

    private static boolean looksLikeJsonObject(String line) {
        String trimmed = line.trim();
        return trimmed.length() >= 2 && trimmed.charAt(0) == '{' && trimmed.charAt(trimmed.length() - 1) == '}';
    }

    private static ParsedJsonFields tryParseJsonLine(String line) {
        try {
            JsonNode node = JSON.readTree(line);
            if (!node.isObject()) {
                return null;
            }
            String level = firstJsonText(node, "level", "severity", "lvl");
            String traceId = firstJsonText(node, "traceId", "trace_id", "correlation_id");
            String spanId = firstJsonText(node, "spanId", "span_id");
            String requestId = firstJsonText(node, "requestId", "request_id");
            String tenantId = firstJsonText(node, "tenantId", "tenant_id");
            String logger = firstJsonText(node, "logger", "logger_name", "component", "subcomponent");
            String thread = firstJsonText(node, "thread", "thread_name");
            String message = firstJsonText(node, "message", "msg", "error", "uri", "path");
            String stack = firstJsonText(node, "stack_trace", "stackTrace", "exception", "err_stack");
            return new ParsedJsonFields(level, traceId, spanId, requestId, tenantId, logger, thread, message, stack);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String firstJsonText(JsonNode node, String... keys) {
        for (String key : keys) {
            JsonNode child = node.get(key);
            if (child != null && !child.isNull() && !child.isObject() && !child.isArray()) {
                String val = child.asText();
                if (StringUtils.hasText(val)) {
                    return val.trim();
                }
            }
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (StringUtils.hasText(v)) {
                return v.trim();
            }
        }
        return null;
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private record SplitMessage(String summary, String stackTrace) {
    }

    private record ParsedJsonFields(
            String level,
            String traceId,
            String spanId,
            String requestId,
            String tenantId,
            String logger,
            String thread,
            String message,
            String stackTrace) {
    }
}
