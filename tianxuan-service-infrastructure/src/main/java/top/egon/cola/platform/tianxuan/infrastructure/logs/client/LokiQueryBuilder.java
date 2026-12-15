package top.egon.cola.platform.tianxuan.infrastructure.logs.client;

import org.springframework.util.StringUtils;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogSearchCriteria;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Strictly parameterized, injection-safe LogQL builder for Tianxuan's 4 runtime log scenarios.
 */
public final class LokiQueryBuilder {

    private static final Pattern SAFE_LABEL_NAME = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]{0,63}$");
    private static final Pattern SAFE_IDENTIFIER_VALUE = Pattern.compile("^[A-Za-z0-9_./:@*-]{1,160}$");
    private static final Pattern SAFE_TRACE_ID = Pattern.compile("^[A-Za-z0-9_.:-]{2,128}$");

    private static final Set<String> EXTERNAL_HOSTS = Set.of(
            "prodpve92", "admin", "dns", "harbor", "gitlab", "nexus"
    );

    private static final Set<String> CONTEXT_ALLOWED_LABELS = Set.of(
            "cluster", "job", "origin", "source", "namespace", "pod", "container",
            "host", "service", "node", "unit", "ceph_daemon", "stream"
    );

    private LokiQueryBuilder() {
    }

    /**
     * Builds one or two bounded LogQL queries for the requested category and filters.
     * PLATFORM with platformSource=ALL fans out across external host services and in-cluster middleware pods.
     */
    public static List<String> buildLogQlQueries(SystemLogSearchCriteria criteria) {
        String category = normalizeCategory(criteria.getCategory());
        List<String> selectors = switch (category) {
            case "PODS" -> List.of(buildPodsSelector(criteria));
            case "CEPH" -> List.of(buildCephSelector(criteria));
            case "OS" -> buildOsSelectors(criteria);
            case "PLATFORM" -> buildPlatformSelectors(criteria);
            default -> throw new OrganizationApplicationException(
                    OrganizationFailureType.VALIDATION,
                    "LOGS_INVALID_CATEGORY",
                    "不支持的日志分类: " + criteria.getCategory()
            );
        };

        String pipelineSuffix = buildPipelineFilters(criteria);
        return selectors.stream().map(sel -> sel + pipelineSuffix).toList();
    }

    public static String buildContextLogQl(Map<String, String> streamLabels) {
        if (streamLabels == null || streamLabels.isEmpty()) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.VALIDATION,
                    "LOGS_CONTEXT_STREAM_REQUIRED",
                    "上下文查询必须指定目标日志流标签"
            );
        }
        Map<String, String> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : streamLabels.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();
            if (!StringUtils.hasText(key) || !StringUtils.hasText(val)) {
                continue;
            }
            if (!CONTEXT_ALLOWED_LABELS.contains(key) || !SAFE_LABEL_NAME.matcher(key).matches()) {
                continue;
            }
            validateSafeIdentifier(key, val);
            sanitized.put(key, val.trim());
        }
        if (sanitized.isEmpty()) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.VALIDATION,
                    "LOGS_CONTEXT_LABELS_INVALID",
                    "未找到合法的日志流定位标签"
            );
        }
        List<String> matchers = new ArrayList<>();
        sanitized.forEach((k, v) -> matchers.add(k + "=\"" + escapeStringLiteral(v) + "\""));
        return "{" + String.join(", ", matchers) + "}";
    }

    public static String buildHistogramMetricQl(String streamAndFilterLogQl, int stepSeconds) {
        int safeStep = Math.max(15, stepSeconds);
        return "sum by (detected_level) (count_over_time(" + streamAndFilterLogQl + "[" + safeStep + "s]))";
    }

    public static int chooseHistogramStepSeconds(long windowSeconds) {
        if (windowSeconds <= 900L) {
            return 30;
        }
        if (windowSeconds <= 3600L) {
            return 120;
        }
        if (windowSeconds <= 21600L) {
            return 900;
        }
        if (windowSeconds <= 86400L) {
            return 3600;
        }
        if (windowSeconds <= 604800L) {
            return 21600;
        }
        return 43200;
    }

    public static String normalizeCategory(String rawCategory) {
        if (!StringUtils.hasText(rawCategory)) {
            return "PODS";
        }
        return rawCategory.trim().toUpperCase(Locale.ROOT);
    }

    private static String buildPodsSelector(SystemLogSearchCriteria criteria) {
        List<String> matchers = new ArrayList<>();
        matchers.add("job=\"kubernetes-pods\"");
        if (hasSpecificFilter(criteria.getNamespace())) {
            String ns = validateSafeIdentifier("namespace", criteria.getNamespace());
            matchers.add("namespace=\"" + escapeStringLiteral(ns) + "\"");
        }
        if (hasSpecificFilter(criteria.getPod())) {
            String pod = validateSafeIdentifier("pod", criteria.getPod());
            matchers.add(buildFlexiblePrefixOrExactMatcher("pod", pod));
        }
        if (hasSpecificFilter(criteria.getContainer())) {
            String container = validateSafeIdentifier("container", criteria.getContainer());
            matchers.add("container=\"" + escapeStringLiteral(container) + "\"");
        }
        if (hasSpecificFilter(criteria.getNode())) {
            String node = validateSafeIdentifier("node", criteria.getNode());
            matchers.add("node=\"" + escapeStringLiteral(node) + "\"");
        }
        return "{" + String.join(", ", matchers) + "}";
    }

    private static List<String> buildPlatformSelectors(SystemLogSearchCriteria criteria) {
        String source = StringUtils.hasText(criteria.getPlatformSource())
                ? criteria.getPlatformSource().trim().toUpperCase(Locale.ROOT)
                : "ALL";
        boolean hasHostOrService = hasSpecificFilter(criteria.getHost()) || hasSpecificFilter(criteria.getService());
        boolean hasK8sNsOrPod = hasSpecificFilter(criteria.getNamespace()) || hasSpecificFilter(criteria.getPod());

        if ("HOST_VM".equals(source) || (hasHostOrService && !hasK8sNsOrPod)) {
            return List.of(buildPlatformHostSelector(criteria));
        }
        if ("K8S_MIDDLEWARE".equals(source) || (hasK8sNsOrPod && !hasHostOrService)) {
            return List.of(buildPlatformK8sMiddlewareSelector(criteria));
        }
        return List.of(
                buildPlatformHostSelector(criteria),
                buildPlatformK8sMiddlewareSelector(criteria)
        );
    }

    private static String buildPlatformHostSelector(SystemLogSearchCriteria criteria) {
        List<String> matchers = new ArrayList<>();
        matchers.add("origin=\"host\"");
        if (hasSpecificFilter(criteria.getHost())) {
            String host = validateSafeIdentifier("host", criteria.getHost());
            matchers.add("host=\"" + escapeStringLiteral(host) + "\"");
        } else {
            matchers.add("host=~\"gitlab|harbor|nexus|prodpve92\"");
        }
        if (hasSpecificFilter(criteria.getService())) {
            String service = validateSafeIdentifier("service", criteria.getService());
            matchers.add(buildFlexiblePrefixOrExactMatcher("service", service));
        } else {
            matchers.add("service=~\"gitlab-.*|harbor-.*|nexus\\\\.service|nginx\\\\.service|pve-nginx-.*\"");
        }
        return "{" + String.join(", ", matchers) + "}";
    }

    private static String buildPlatformK8sMiddlewareSelector(SystemLogSearchCriteria criteria) {
        List<String> matchers = new ArrayList<>();
        matchers.add("job=\"kubernetes-pods\"");
        if (hasSpecificFilter(criteria.getNamespace())) {
            String ns = validateSafeIdentifier("namespace", criteria.getNamespace());
            matchers.add("namespace=\"" + escapeStringLiteral(ns) + "\"");
        } else {
            matchers.add("namespace=~\"data-test|data-prod|argocd|observability|platform-access\"");
        }
        if (hasSpecificFilter(criteria.getPod())) {
            String pod = validateSafeIdentifier("pod", criteria.getPod());
            matchers.add(buildFlexiblePrefixOrExactMatcher("pod", pod));
        }
        return "{" + String.join(", ", matchers) + "}";
    }

    private static String buildCephSelector(SystemLogSearchCriteria criteria) {
        List<String> matchers = new ArrayList<>();
        matchers.add("job=\"storage-journal\"");
        if (hasSpecificFilter(criteria.getNode())) {
            String node = validateSafeIdentifier("node", criteria.getNode());
            matchers.add("node=\"" + escapeStringLiteral(node) + "\"");
        }
        if (hasSpecificFilter(criteria.getCephDaemon())) {
            String daemon = validateSafeIdentifier("cephDaemon", criteria.getCephDaemon());
            matchers.add("ceph_daemon=\"" + escapeStringLiteral(daemon) + "\"");
        }
        if (hasSpecificFilter(criteria.getUnit())) {
            String unit = validateSafeIdentifier("unit", criteria.getUnit());
            matchers.add(buildFlexiblePrefixOrExactMatcher("unit", unit));
        }
        return "{" + String.join(", ", matchers) + "}";
    }

    private static List<String> buildOsSelectors(SystemLogSearchCriteria criteria) {
        String osSource = StringUtils.hasText(criteria.getOsSource())
                ? criteria.getOsSource().trim().toUpperCase(Locale.ROOT)
                : "ALL";
        String targetMachine = hasSpecificFilter(criteria.getNode())
                ? validateSafeIdentifier("node", criteria.getNode())
                : (hasSpecificFilter(criteria.getHost()) ? validateSafeIdentifier("host", criteria.getHost()) : null);
        String targetUnit = hasSpecificFilter(criteria.getUnit())
                ? validateSafeIdentifier("unit", criteria.getUnit())
                : (hasSpecificFilter(criteria.getService()) ? validateSafeIdentifier("service", criteria.getService()) : null);

        if ("K8S_NODE".equals(osSource) || (targetMachine != null && !EXTERNAL_HOSTS.contains(targetMachine))) {
            List<String> matchers = new ArrayList<>();
            matchers.add("job=\"node-journal\"");
            if (targetMachine != null) {
                matchers.add("node=\"" + escapeStringLiteral(targetMachine) + "\"");
            }
            if (targetUnit != null) {
                matchers.add(buildFlexiblePrefixOrExactMatcher("unit", targetUnit));
            }
            return List.of("{" + String.join(", ", matchers) + "}");
        }

        if ("EXTERNAL_HOST".equals(osSource) || (targetMachine != null && EXTERNAL_HOSTS.contains(targetMachine))) {
            List<String> matchers = new ArrayList<>();
            matchers.add("origin=\"host\"");
            matchers.add("source=\"journal\"");
            matchers.add("service!=\"nexus.service\"");
            if (targetMachine != null) {
                matchers.add("host=\"" + escapeStringLiteral(targetMachine) + "\"");
            }
            if (targetUnit != null) {
                matchers.add(buildFlexiblePrefixOrExactMatcher("service", targetUnit));
            }
            return List.of("{" + String.join(", ", matchers) + "}");
        }

        if (targetUnit != null) {
            return List.of(
                    "{job=\"node-journal\", " + buildFlexiblePrefixOrExactMatcher("unit", targetUnit) + "}",
                    "{origin=\"host\", source=\"journal\", service!=\"nexus.service\", " + buildFlexiblePrefixOrExactMatcher("service", targetUnit) + "}"
            );
        }
        return List.of("{origin=~\"k8s-node|host\", source!=\"service-file\", service!=\"nexus.service\"}");
    }

    private static String buildPipelineFilters(SystemLogSearchCriteria criteria) {
        StringBuilder sb = new StringBuilder();
        if (hasSpecificFilter(criteria.getTraceId())) {
            String trace = criteria.getTraceId().trim();
            if (!SAFE_TRACE_ID.matcher(trace).matches()) {
                throw new OrganizationApplicationException(
                        OrganizationFailureType.VALIDATION,
                        "LOGS_INVALID_TRACE_ID",
                        "Trace ID 格式不合法"
                );
            }
            sb.append(" |= \"").append(escapeStringLiteral(trace)).append('"');
        }
        if (StringUtils.hasText(criteria.getKeyword())) {
            String kw = criteria.getKeyword().trim();
            if (kw.length() > 200) {
                throw new OrganizationApplicationException(
                        OrganizationFailureType.VALIDATION,
                        "LOGS_KEYWORD_TOO_LONG",
                        "检索关键字长度不能超过 200 个字符"
                );
            }
            sb.append(" |~ \"(?i)").append(escapeRegexLiteralForDoubleQuotedLogQl(kw)).append('"');
        }
        if (hasSpecificFilter(criteria.getLevel())) {
            String lvl = criteria.getLevel().trim().toUpperCase(Locale.ROOT);
            switch (lvl) {
                case "ERROR" -> sb.append(" | detected_level=~\"error|critical|fatal\"");
                case "WARN" -> sb.append(" | detected_level=~\"warn|warning\"");
                case "INFO" -> sb.append(" | detected_level=\"info\"");
                case "DEBUG" -> sb.append(" | detected_level=~\"debug|trace\"");
                default -> {
                }
            }
        }
        return sb.toString();
    }

    private static String buildFlexiblePrefixOrExactMatcher(String label, String value) {
        if (value.contains("*")) {
            return label + "=~\"" + safeWildcardToRegex(value) + "\"";
        }
        return label + "=~\"" + escapeRegexLiteralForDoubleQuotedLogQl(value) + ".*\"";
    }

    private static boolean hasSpecificFilter(String val) {
        return StringUtils.hasText(val) && !"ALL".equalsIgnoreCase(val.trim());
    }

    private static String validateSafeIdentifier(String fieldName, String rawValue) {
        String trimmed = rawValue.trim();
        if (!SAFE_IDENTIFIER_VALUE.matcher(trimmed).matches()) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.VALIDATION,
                    "LOGS_INVALID_FILTER_VALUE",
                    "过滤参数 " + fieldName + " 包含不支持的字符: " + trimmed
            );
        }
        return trimmed;
    }

    private static String safeWildcardToRegex(String wildcardValue) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < wildcardValue.length(); i++) {
            char c = wildcardValue.charAt(i);
            if (c == '*') {
                regex.append(".*");
            } else if ("\\.[]{}()+?^$|".indexOf(c) >= 0) {
                regex.append("\\\\").append(c);
            } else if (c == '"') {
                regex.append("\\\"");
            } else if (c >= 32) {
                regex.append(c);
            }
        }
        return regex.toString();
    }

    private static String escapeRegexLiteralForDoubleQuotedLogQl(String literal) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < literal.length(); i++) {
            char c = literal.charAt(i);
            if ("\\.[]{}()*+?^$|".indexOf(c) >= 0) {
                sb.append("\\\\").append(c);
            } else if (c == '"') {
                sb.append("\\\"");
            } else if (c >= 32) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String escapeStringLiteral(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "")
                .replace("\n", "");
    }
}
