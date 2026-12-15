package top.egon.cola.platform.tianxuan.infrastructure.logs.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogContextQuery;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogEntrySnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogFacetSnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogQueryReport;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogSearchCriteria;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogVolumeBucket;
import top.egon.cola.platform.tianxuan.domain.logs.service.SystemLogDomainService;
import top.egon.cola.platform.tianxuan.infrastructure.logs.client.LokiHttpApiClient;
import top.egon.cola.platform.tianxuan.infrastructure.logs.client.LokiLogLineParser;
import top.egon.cola.platform.tianxuan.infrastructure.logs.client.LokiQueryBuilder;
import top.egon.cola.platform.tianxuan.infrastructure.logs.config.TianxuanLokiProperties;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Infrastructure implementation of Tianxuan unified system runtime logs backed by Grafana Loki.
 */
@Slf4j
@Service("systemLogDomainService")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class SystemLogDomainServiceImpl implements SystemLogDomainService {

    private static final List<String> BASELINE_NAMESPACES = List.of(
            "ziwei-test", "data-test", "observability", "observability-node", "argocd", "platform-access", "kube-system"
    );

    private static final List<String> BASELINE_MIDDLEWARE_NAMESPACES = List.of(
            "data-test", "argocd", "observability", "platform-access"
    );

    private static final List<String> BASELINE_PLATFORM_HOSTS = List.of(
            "gitlab", "harbor", "nexus", "prodpve92"
    );

    private static final List<String> BASELINE_PLATFORM_SERVICES = List.of(
            "gitlab-workhorse", "gitlab-sidekiq", "gitlab-gitaly", "gitlab-postgresql", "gitlab-redis",
            "harbor-core", "harbor-registry", "harbor-jobservice", "harbor-trivy",
            "nexus.service", "nginx.service", "pve-nginx-access", "pve-nginx-error"
    );

    private static final List<String> BASELINE_CEPH_NODES = List.of("storage01", "storage02", "storage03");

    private static final List<String> BASELINE_CEPH_DAEMONS = List.of(
            "mon", "mgr", "osd", "mds", "rgw", "nfs", "crash"
    );

    private static final List<String> BASELINE_OS_K8S_NODES = List.of(
            "cp01", "cp02", "cp03",
            "infra01", "infra02",
            "storage01", "storage02", "storage03",
            "worker01", "worker02"
    );

    private static final List<String> BASELINE_OS_EXTERNAL_HOSTS = List.of(
            "prodpve92", "admin", "dns", "harbor", "gitlab", "nexus"
    );

    private static final List<String> BASELINE_OS_UNITS = List.of(
            "kernel", "kubelet.service", "containerd.service", "sshd.service", "ssh.service",
            "chronyd.service", "crond.service", "cron.service", "NetworkManager.service",
            "systemd-journald.service", "auditd.service", "named.service",
            "pvedaemon.service", "pveproxy.service", "ipsec.service", "mihomo.service"
    );

    @Qualifier("tianxuan.logs-top.egon.cola.platform.tianxuan.infrastructure.logs.config.TianxuanLokiProperties")
    private final TianxuanLokiProperties properties;

    @Qualifier("lokiHttpApiClient")
    private final LokiHttpApiClient lokiClient;

    @Override
    public SystemLogFacetSnapshot getFacets(String namespace, String pod) {
        Instant end = Instant.now();
        Instant start = end.minus(Duration.ofHours(24));

        if (!lokiClient.isConfigured()) {
            return SystemLogFacetSnapshot.builder()
                    .lokiConnected(false)
                    .statusMessage("Loki 统一日志网关尚未启用")
                    .observedAt(end)
                    .namespaces(BASELINE_NAMESPACES)
                    .pods(List.of())
                    .containers(List.of())
                    .hosts(BASELINE_PLATFORM_HOSTS)
                    .platformServices(BASELINE_PLATFORM_SERVICES)
                    .middlewareNamespaces(BASELINE_MIDDLEWARE_NAMESPACES)
                    .cephNodes(BASELINE_CEPH_NODES)
                    .cephDaemons(BASELINE_CEPH_DAEMONS)
                    .osK8sNodes(BASELINE_OS_K8S_NODES)
                    .osExternalHosts(BASELINE_OS_EXTERNAL_HOSTS)
                    .osUnits(BASELINE_OS_UNITS)
                    .build();
        }

        List<String> dynamicNamespaces = lokiClient.fetchLabelValues("namespace", null, start, end);
        boolean connected = !dynamicNamespaces.isEmpty();

        String safeNs = sanitizeTokenOrFallback(namespace, "ziwei-test");
        String podQuery = "{job=\"kubernetes-pods\", namespace=\"" + LokiQueryBuilder.escapeStringLiteral(safeNs) + "\"}";
        List<String> pods = lokiClient.fetchLabelValues("pod", podQuery, start, end).stream().sorted().toList();

        String safePod = sanitizeTokenOrFallback(pod, null);
        String containerQuery = safePod != null
                ? "{job=\"kubernetes-pods\", namespace=\"" + LokiQueryBuilder.escapeStringLiteral(safeNs)
                + "\", pod=\"" + LokiQueryBuilder.escapeStringLiteral(safePod) + "\"}"
                : podQuery;
        List<String> containers = lokiClient.fetchLabelValues("container", containerQuery, start, end).stream().sorted().toList();

        List<String> dynamicServices = lokiClient.fetchLabelValues("service", null, start, end);
        List<String> dynamicUnits = lokiClient.fetchLabelValues("unit", null, start, end).stream()
                .filter(u -> !u.startsWith("ceph-"))
                .toList();
        List<String> dynamicDaemons = lokiClient.fetchLabelValues("ceph_daemon", null, start, end);

        List<String> platformServices = mergeOrdered(
                BASELINE_PLATFORM_SERVICES,
                dynamicServices.stream()
                        .filter(s -> s.startsWith("gitlab-") || s.startsWith("harbor-")
                                || "nexus.service".equals(s) || "nginx.service".equals(s) || s.startsWith("pve-nginx-"))
                        .toList()
        );

        List<String> osUnits = mergeOrdered(
                BASELINE_OS_UNITS,
                dynamicUnits
        );

        return SystemLogFacetSnapshot.builder()
                .lokiConnected(connected)
                .statusMessage(connected ? "Grafana Loki 3.7 统一日志存储已连接" : "未能从 Loki 获取实时标签，已回退静态拓扑")
                .observedAt(end)
                .namespaces(mergeOrdered(BASELINE_NAMESPACES, dynamicNamespaces))
                .pods(pods)
                .containers(containers)
                .hosts(BASELINE_PLATFORM_HOSTS)
                .platformServices(platformServices)
                .middlewareNamespaces(BASELINE_MIDDLEWARE_NAMESPACES)
                .cephNodes(BASELINE_CEPH_NODES)
                .cephDaemons(mergeOrdered(BASELINE_CEPH_DAEMONS, dynamicDaemons))
                .osK8sNodes(BASELINE_OS_K8S_NODES)
                .osExternalHosts(BASELINE_OS_EXTERNAL_HOSTS)
                .osUnits(osUnits)
                .build();
    }

    @Override
    public SystemLogQueryReport queryLogs(SystemLogSearchCriteria criteria) {
        SystemLogSearchCriteria effective = criteria != null ? criteria : new SystemLogSearchCriteria();
        String category = LokiQueryBuilder.normalizeCategory(effective.getCategory());
        int resolvedLimit = clamp(
                effective.getLimit() != null ? effective.getLimit() : properties.getDefaultLimit(),
                1,
                properties.getMaxLimit()
        );
        TimeWindow window = resolveTimeWindow(effective);
        String direction = "FORWARD".equalsIgnoreCase(effective.getDirection()) ? "FORWARD" : "BACKWARD";

        List<String> logQlList = LokiQueryBuilder.buildLogQlQueries(effective);
        int stepSeconds = LokiQueryBuilder.chooseHistogramStepSeconds(window.durationSeconds());

        List<SystemLogEntrySnapshot> combinedEntries = new ArrayList<>();
        List<Map<Long, LokiHttpApiClient.BucketAccumulator>> bucketMaps = new ArrayList<>();
        boolean anyConnected = false;
        String lastMessage = "Loki 日志网关未连接";

        for (String logQl : logQlList) {
            LokiHttpApiClient.StreamBatchResult batch = lokiClient.queryStreams(
                    category, logQl, window.start(), window.end(), resolvedLimit, direction);
            if (batch.connected()) {
                anyConnected = true;
                lastMessage = batch.statusMessage();
                combinedEntries.addAll(batch.entries());
                bucketMaps.add(lokiClient.queryVolumeHistogram(logQl, window.start(), window.end(), stepSeconds));
            } else {
                lastMessage = batch.statusMessage();
            }
        }

        Comparator<SystemLogEntrySnapshot> comparator = Comparator.comparingLong(
                entry -> parseNsSafe(entry.getTimestampNs()));
        if ("BACKWARD".equals(direction)) {
            comparator = comparator.reversed();
        }
        combinedEntries.sort(comparator);

        boolean truncated = combinedEntries.size() >= resolvedLimit;
        List<SystemLogEntrySnapshot> finalEntries = combinedEntries.size() > resolvedLimit
                ? combinedEntries.subList(0, resolvedLimit)
                : combinedEntries;

        List<SystemLogVolumeBucket> buckets = anyConnected
                ? LokiHttpApiClient.mergeAndFinalizeBuckets(bucketMaps, window.start(), window.end(), stepSeconds)
                : List.of();
        long windowTotal = buckets.stream().mapToLong(SystemLogVolumeBucket::getTotalCount).sum();
        long windowErrors = buckets.stream().mapToLong(SystemLogVolumeBucket::getErrorCount).sum();
        long windowWarns = buckets.stream().mapToLong(SystemLogVolumeBucket::getWarnCount).sum();
        if (windowTotal < finalEntries.size()) {
            windowTotal = finalEntries.size();
        }

        return SystemLogQueryReport.builder()
                .lokiConnected(anyConnected)
                .statusMessage(lastMessage)
                .category(category)
                .executedLogQl(String.join("  ⊕  ", logQlList))
                .startTime(window.start())
                .endTime(window.end())
                .limit(resolvedLimit)
                .returnedCount(finalEntries.size())
                .windowTotalCount(windowTotal)
                .windowErrorCount(windowErrors)
                .windowWarnCount(windowWarns)
                .truncated(truncated)
                .observedAt(Instant.now())
                .volumeBuckets(buckets)
                .entries(finalEntries)
                .build();
    }

    @Override
    public SystemLogQueryReport queryContext(SystemLogContextQuery contextQuery) {
        if (contextQuery == null || !StringUtils.hasText(contextQuery.getAnchorTimestampNs())) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.VALIDATION,
                    "LOGS_CONTEXT_TIMESTAMP_REQUIRED",
                    "上下文查询必须提供锚点纳秒时间戳"
            );
        }
        Instant anchor = LokiLogLineParser.parseTimestampNs(contextQuery.getAnchorTimestampNs());
        int windowSec = clamp(contextQuery.getWindowSeconds() != null ? contextQuery.getWindowSeconds() : 30, 5, 300);
        int limit = clamp(contextQuery.getLimit() != null ? contextQuery.getLimit() : 120, 10, 400);

        Instant start = anchor.minusSeconds(windowSec);
        Instant end = anchor.plusSeconds(windowSec);
        String logQl = LokiQueryBuilder.buildContextLogQl(contextQuery.getStreamLabels());

        LokiHttpApiClient.StreamBatchResult batch = lokiClient.queryStreams(
                "PODS", logQl, start, end, limit, "FORWARD");
        List<SystemLogEntrySnapshot> entries = new ArrayList<>(batch.entries());
        entries.sort(Comparator.comparingLong(e -> parseNsSafe(e.getTimestampNs())));

        return SystemLogQueryReport.builder()
                .lokiConnected(batch.connected())
                .statusMessage(batch.statusMessage())
                .category("CONTEXT")
                .executedLogQl(logQl)
                .startTime(start)
                .endTime(end)
                .limit(limit)
                .returnedCount(entries.size())
                .windowTotalCount(entries.size())
                .windowErrorCount(entries.stream().filter(e -> "ERROR".equals(e.getLevel())).count())
                .windowWarnCount(entries.stream().filter(e -> "WARN".equals(e.getLevel())).count())
                .truncated(entries.size() >= limit)
                .observedAt(Instant.now())
                .volumeBuckets(List.of())
                .entries(entries)
                .build();
    }

    private TimeWindow resolveTimeWindow(SystemLogSearchCriteria criteria) {
        Instant now = Instant.now();
        Instant end = criteria.getEndTime() != null ? criteria.getEndTime() : now;
        Instant start;
        if (criteria.getStartTime() != null) {
            start = criteria.getStartTime();
        } else {
            int mins = clamp(
                    criteria.getLookbackMinutes() != null
                            ? criteria.getLookbackMinutes()
                            : properties.getDefaultLookbackMinutes(),
                    1,
                    properties.getMaxLookbackMinutes()
            );
            start = end.minus(Duration.ofMinutes(mins));
        }
        if (!start.isBefore(end)) {
            start = end.minus(Duration.ofMinutes(15));
        }
        long maxSec = properties.getMaxLookbackMinutes() * 60L;
        if (Duration.between(start, end).getSeconds() > maxSec) {
            start = end.minusSeconds(maxSec);
        }
        return new TimeWindow(start, end);
    }

    private static List<String> mergeOrdered(List<String> baseline, List<String> dynamic) {
        Set<String> merged = new LinkedHashSet<>(baseline);
        if (dynamic != null) {
            dynamic.stream().filter(StringUtils::hasText).map(String::trim).sorted().forEach(merged::add);
        }
        return List.copyOf(merged);
    }

    private static String sanitizeTokenOrFallback(String value, String fallback) {
        if (!StringUtils.hasText(value) || "ALL".equalsIgnoreCase(value.trim())) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.matches("^[A-Za-z0-9_./:@-]{1,160}$") ? trimmed : fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long parseNsSafe(String ns) {
        try {
            return Long.parseLong(ns);
        } catch (Exception ex) {
            return 0L;
        }
    }

    private record TimeWindow(Instant start, Instant end) {
        long durationSeconds() {
            return Math.max(60L, Duration.between(start, end).getSeconds());
        }
    }
}
