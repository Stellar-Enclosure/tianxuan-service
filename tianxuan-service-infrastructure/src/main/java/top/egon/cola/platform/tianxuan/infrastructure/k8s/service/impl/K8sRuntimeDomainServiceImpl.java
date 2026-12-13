package top.egon.cola.platform.tianxuan.infrastructure.k8s.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import top.egon.cola.component.common.trace.TraceContext;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sConfigMapSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sEventSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOperationOutcome;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOverviewReport;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodLogSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sServiceSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadDetail;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.service.K8sRuntimeDomainService;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.po.DtpAuditEventPO;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.repo.DtpAuditEventRepository;
import top.egon.cola.platform.tianxuan.infrastructure.k8s.client.KubernetesHttpApiClient;
import top.egon.cola.platform.tianxuan.infrastructure.k8s.client.KubernetesResourceParser;
import top.egon.cola.platform.tianxuan.infrastructure.k8s.config.TianxuanK8sProperties;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Infrastructure implementation of direct Kubernetes runtime observation and audited GitOps-safe operations.
 */
@Slf4j
@Service("k8sRuntimeDomainService")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class K8sRuntimeDomainServiceImpl implements K8sRuntimeDomainService {

    @Qualifier("tianxuan.k8s-top.egon.cola.platform.tianxuan.infrastructure.k8s.config.TianxuanK8sProperties")
    private final TianxuanK8sProperties properties;

    @Qualifier("kubernetesHttpApiClient")
    private final KubernetesHttpApiClient apiClient;

    @Qualifier("dtpAuditEventRepository")
    private final DtpAuditEventRepository auditRepository;

    @Override
    public List<String> listManagedNamespaces() {
        List<String> configured = properties.getManagedNamespaces();
        if (configured == null || configured.isEmpty()) {
            return List.of("ziwei-test");
        }
        return configured.stream().filter(StringUtils::hasText).map(String::trim).distinct().toList();
    }

    @Override
    public K8sOverviewReport getOverviewReport(String namespace) {
        List<String> managed = listManagedNamespaces();
        List<String> targetNamespaces = resolveTargetNamespaces(namespace, managed);
        String selectedNs = StringUtils.hasText(namespace) && !"ALL".equalsIgnoreCase(namespace.trim())
                ? namespace.trim()
                : "ALL";

        if (!apiClient.isCredentialAvailable()) {
            return K8sOverviewReport.builder()
                    .connected(false)
                    .connectionMessage("当前环境未挂载 Kubernetes ServiceAccount 凭据（集群内运行自动启用）")
                    .clusterId(properties.getClusterId())
                    .managedNamespaces(managed)
                    .selectedNamespace(selectedNs)
                    .observedAt(Instant.now())
                    .namespaceBreakdown(List.of())
                    .anomalies(List.of())
                    .build();
        }

        int totalDeployments = 0;
        int readyDeployments = 0;
        int totalStatefulSets = 0;
        int readyStatefulSets = 0;
        int totalJobs = 0;
        int totalCronJobs = 0;

        int totalPods = 0;
        int runningReadyPods = 0;
        int runningNotReadyPods = 0;
        int pendingPods = 0;
        int failedPods = 0;
        int succeededPods = 0;
        long totalRestarts = 0L;

        int totalServices = 0;
        int healthyServices = 0;
        int degradedServices = 0;
        int totalEndpoints = 0;
        int readyEndpoints = 0;

        int totalConfigMaps = 0;
        int warningEvents = 0;
        int normalEvents = 0;

        long cpuReq = 0L;
        long cpuLim = 0L;
        long memReq = 0L;
        long memLim = 0L;

        List<K8sOverviewReport.K8sNamespaceSummary> breakdown = new ArrayList<>();
        List<K8sOverviewReport.K8sAnomalyItem> anomalies = new ArrayList<>();
        String lastError = null;

        for (String ns : targetNamespaces) {
            try {
                NamespaceBundle bundle = loadNamespaceBundle(ns);
                int nsWorkloads = 0;
                int nsReadyWorkloads = 0;
                long nsCpuReq = 0L;
                long nsCpuLim = 0L;
                long nsMemReq = 0L;
                long nsMemLim = 0L;

                for (K8sWorkloadSnapshot w : bundle.workloads) {
                    switch (w.getKind()) {
                        case "Deployment" -> {
                            totalDeployments++;
                            nsWorkloads++;
                            if (w.isHealthy()) {
                                readyDeployments++;
                                nsReadyWorkloads++;
                            } else {
                                anomalies.add(K8sOverviewReport.K8sAnomalyItem.builder()
                                        .namespace(ns)
                                        .kind("Deployment")
                                        .name(w.getName())
                                        .severity("HIGH")
                                        .reason(w.getStatusReason())
                                        .detail("Ready " + w.getReadyReplicas() + "/" + w.getReplicas())
                                        .restartCount(0)
                                        .observedAt(Instant.now())
                                        .build());
                            }
                        }
                        case "StatefulSet" -> {
                            totalStatefulSets++;
                            nsWorkloads++;
                            if (w.isHealthy()) {
                                readyStatefulSets++;
                                nsReadyWorkloads++;
                            } else {
                                anomalies.add(K8sOverviewReport.K8sAnomalyItem.builder()
                                        .namespace(ns)
                                        .kind("StatefulSet")
                                        .name(w.getName())
                                        .severity("HIGH")
                                        .reason(w.getStatusReason())
                                        .detail("Ready " + w.getReadyReplicas() + "/" + w.getReplicas())
                                        .restartCount(0)
                                        .observedAt(Instant.now())
                                        .build());
                            }
                        }
                        case "Job" -> totalJobs++;
                        case "CronJob" -> totalCronJobs++;
                        default -> {
                        }
                    }
                    if ("Deployment".equals(w.getKind()) || "StatefulSet".equals(w.getKind())) {
                        nsCpuReq += w.getCpuRequestMillis();
                        nsCpuLim += w.getCpuLimitMillis();
                        nsMemReq += w.getMemoryRequestBytes();
                        nsMemLim += w.getMemoryLimitBytes();
                    }
                }

                int nsPods = bundle.pods.size();
                int nsReadyPods = 0;
                int nsAbnormalPods = 0;
                long nsRestarts = 0L;
                for (K8sPodSnapshot p : bundle.pods) {
                    totalPods++;
                    nsRestarts += p.getRestartCount();
                    totalRestarts += p.getRestartCount();
                    String phase = p.getPhase();
                    if ("Succeeded".equalsIgnoreCase(phase)) {
                        succeededPods++;
                    } else if ("Failed".equalsIgnoreCase(phase)) {
                        failedPods++;
                        nsAbnormalPods++;
                        anomalies.add(K8sOverviewReport.K8sAnomalyItem.builder()
                                .namespace(ns)
                                .kind("Pod")
                                .name(p.getName())
                                .severity("HIGH")
                                .reason(p.getLastTerminationReason() != null ? p.getLastTerminationReason() : "POD_FAILED")
                                .detail("Phase=Failed, Node=" + p.getNodeName())
                                .restartCount(p.getRestartCount())
                                .observedAt(p.getStartedAt())
                                .build());
                    } else if ("Pending".equalsIgnoreCase(phase)) {
                        pendingPods++;
                        nsAbnormalPods++;
                    } else if (p.isReady()) {
                        runningReadyPods++;
                        nsReadyPods++;
                        if (p.getRestartCount() > 0) {
                            anomalies.add(K8sOverviewReport.K8sAnomalyItem.builder()
                                    .namespace(ns)
                                    .kind("Pod")
                                    .name(p.getName())
                                    .severity("MEDIUM")
                                    .reason(p.getLastTerminationReason() != null ? p.getLastTerminationReason() : "RESTARTED")
                                    .detail("Restarts=" + p.getRestartCount() + ", Node=" + p.getNodeName())
                                    .restartCount(p.getRestartCount())
                                    .observedAt(p.getStartedAt())
                                    .build());
                        }
                    } else {
                        runningNotReadyPods++;
                        nsAbnormalPods++;
                        anomalies.add(K8sOverviewReport.K8sAnomalyItem.builder()
                                .namespace(ns)
                                .kind("Pod")
                                .name(p.getName())
                                .severity("HIGH")
                                .reason(p.getLastTerminationReason() != null ? p.getLastTerminationReason() : "READINESS_UNHEALTHY")
                                .detail("Ready " + p.getReadyContainers() + "/" + p.getTotalContainers() + ", Restarts=" + p.getRestartCount())
                                .restartCount(p.getRestartCount())
                                .observedAt(p.getStartedAt())
                                .build());
                    }
                }

                int nsReadyEndpoints = 0;
                for (K8sServiceSnapshot s : bundle.services) {
                    totalServices++;
                    if (s.isHealthy()) {
                        healthyServices++;
                    } else {
                        degradedServices++;
                    }
                    totalEndpoints += s.getTotalEndpoints();
                    readyEndpoints += s.getReadyEndpoints();
                    nsReadyEndpoints += s.getReadyEndpoints();
                }

                totalConfigMaps += bundle.configMaps.size();

                int nsWarnings = 0;
                for (K8sEventSnapshot ev : bundle.events) {
                    if ("Warning".equalsIgnoreCase(ev.getType())) {
                        warningEvents++;
                        nsWarnings++;
                    } else {
                        normalEvents++;
                    }
                }

                cpuReq += nsCpuReq;
                cpuLim += nsCpuLim;
                memReq += nsMemReq;
                memLim += nsMemLim;

                breakdown.add(K8sOverviewReport.K8sNamespaceSummary.builder()
                        .namespace(ns)
                        .workloadCount(nsWorkloads)
                        .readyWorkloadCount(nsReadyWorkloads)
                        .podCount(nsPods)
                        .readyPodCount(nsReadyPods)
                        .abnormalPodCount(nsAbnormalPods)
                        .serviceCount(bundle.services.size())
                        .readyEndpointCount(nsReadyEndpoints)
                        .warningEventCount(nsWarnings)
                        .totalRestarts(nsRestarts)
                        .cpuRequestMillis(nsCpuReq)
                        .cpuLimitMillis(nsCpuLim)
                        .memoryRequestBytes(nsMemReq)
                        .memoryLimitBytes(nsMemLim)
                        .build());
            } catch (RuntimeException ex) {
                log.warn("读取命名空间 {} K8s 概览数据失败: {}", ns, ex.getMessage());
                lastError = ex.getMessage();
            }
        }

        anomalies.sort((a, b) -> {
            int sevA = "HIGH".equals(a.getSeverity()) ? 2 : 1;
            int sevB = "HIGH".equals(b.getSeverity()) ? 2 : 1;
            if (sevA != sevB) {
                return Integer.compare(sevB, sevA);
            }
            return Integer.compare(b.getRestartCount(), a.getRestartCount());
        });

        boolean anyLoaded = !breakdown.isEmpty();
        return K8sOverviewReport.builder()
                .connected(anyLoaded)
                .connectionMessage(anyLoaded ? "Kubernetes API 实时观测已连接" : (lastError != null ? lastError : "无法读取受管命名空间"))
                .clusterId(properties.getClusterId())
                .managedNamespaces(managed)
                .selectedNamespace(selectedNs)
                .observedAt(Instant.now())
                .totalDeployments(totalDeployments)
                .readyDeployments(readyDeployments)
                .totalStatefulSets(totalStatefulSets)
                .readyStatefulSets(readyStatefulSets)
                .totalJobs(totalJobs)
                .totalCronJobs(totalCronJobs)
                .totalPods(totalPods)
                .runningReadyPods(runningReadyPods)
                .runningNotReadyPods(runningNotReadyPods)
                .pendingPods(pendingPods)
                .failedPods(failedPods)
                .succeededPods(succeededPods)
                .totalRestarts(totalRestarts)
                .totalServices(totalServices)
                .healthyServices(healthyServices)
                .degradedServices(degradedServices)
                .totalEndpoints(totalEndpoints)
                .readyEndpoints(readyEndpoints)
                .totalConfigMaps(totalConfigMaps)
                .warningEventCount(warningEvents)
                .normalEventCount(normalEvents)
                .cpuRequestMillis(cpuReq)
                .cpuLimitMillis(cpuLim)
                .memoryRequestBytes(memReq)
                .memoryLimitBytes(memLim)
                .namespaceBreakdown(breakdown)
                .anomalies(anomalies.stream().limit(20).toList())
                .build();
    }

    @Override
    public List<K8sWorkloadSnapshot> listWorkloads(String namespace, String kind, String keyword) {
        if (!apiClient.isCredentialAvailable()) {
            return List.of();
        }
        List<String> targets = resolveTargetNamespaces(namespace, listManagedNamespaces());
        String kw = normalizeKeyword(keyword);
        List<K8sWorkloadSnapshot> result = new ArrayList<>();
        for (String ns : targets) {
            for (K8sWorkloadSnapshot w : loadWorkloadsOnly(ns)) {
                if (StringUtils.hasText(kind) && !w.getKind().equalsIgnoreCase(kind.trim())) {
                    continue;
                }
                if (kw != null && !containsIgnoreCase(w.getName(), kw)
                        && !containsIgnoreCase(w.getAppName(), kw)
                        && !containsIgnoreCase(w.getPrimaryImage(), kw)) {
                    continue;
                }
                result.add(w);
            }
        }
        result.sort(Comparator.comparing(K8sWorkloadSnapshot::isHealthy)
                .thenComparing(K8sWorkloadSnapshot::getNamespace)
                .thenComparing(K8sWorkloadSnapshot::getKind)
                .thenComparing(K8sWorkloadSnapshot::getName));
        return result;
    }

    @Override
    public Optional<K8sWorkloadDetail> getWorkloadDetail(String namespace, String kind, String name) {
        requireManagedNamespace(namespace);
        if (!apiClient.isCredentialAvailable()) {
            return Optional.empty();
        }
        NamespaceBundle bundle = loadNamespaceBundle(namespace);
        Optional<K8sWorkloadSnapshot> target = bundle.workloads.stream()
                .filter(w -> w.getKind().equalsIgnoreCase(kind) && w.getName().equals(name))
                .findFirst();
        if (target.isEmpty()) {
            return Optional.empty();
        }
        K8sWorkloadSnapshot workload = target.get();
        List<K8sPodSnapshot> matchingPods = bundle.pods.stream()
                .filter(p -> workload.getName().equals(p.getWorkloadName())
                        && workload.getKind().equalsIgnoreCase(p.getWorkloadKind()))
                .toList();
        List<K8sWorkloadDetail.K8sReplicaSetSummary> replicaSets = new ArrayList<>();
        if ("Deployment".equalsIgnoreCase(workload.getKind())) {
            for (JsonNode rs : bundle.replicaSetsByUid.values()) {
                JsonNode owner = KubernetesResourceParser.controllerOwner(rs.path("metadata").path("ownerReferences"));
                if (owner != null && workload.getName().equals(KubernetesResourceParser.text(owner, "name"))) {
                    replicaSets.add(KubernetesResourceParser.parseReplicaSetSummary(rs));
                }
            }
            replicaSets.sort(Comparator.comparing(K8sWorkloadDetail.K8sReplicaSetSummary::getCreatedAt,
                    Comparator.nullsLast(Comparator.reverseOrder())));
        }
        List<K8sEventSnapshot> events = bundle.events.stream()
                .filter(e -> workload.getName().equals(e.getInvolvedName())
                        || matchingPods.stream().anyMatch(p -> p.getName().equals(e.getInvolvedName())))
                .limit(50)
                .toList();
        return Optional.of(K8sWorkloadDetail.builder()
                .workload(workload)
                .replicaSets(replicaSets)
                .pods(matchingPods)
                .events(events)
                .build());
    }

    @Override
    public List<K8sServiceSnapshot> listServices(String namespace, String appCode, String keyword) {
        if (!apiClient.isCredentialAvailable()) {
            return List.of();
        }
        List<String> targets = resolveTargetNamespaces(namespace, listManagedNamespaces());
        String kw = normalizeKeyword(keyword);
        List<K8sServiceSnapshot> result = new ArrayList<>();
        for (String ns : targets) {
            NamespaceBundle bundle = loadServicesAndPodsOnly(ns);
            for (K8sServiceSnapshot svc : bundle.services) {
                if (StringUtils.hasText(appCode) && !appCode.trim().equalsIgnoreCase(svc.getAppCode())) {
                    continue;
                }
                if (kw != null && !containsIgnoreCase(svc.getName(), kw)
                        && !containsIgnoreCase(svc.getAppCode(), kw)
                        && !containsIgnoreCase(svc.getClusterIp(), kw)) {
                    continue;
                }
                result.add(svc);
            }
        }
        result.sort(Comparator.comparing(K8sServiceSnapshot::getNamespace)
                .thenComparing(K8sServiceSnapshot::getAppCode)
                .thenComparing(K8sServiceSnapshot::getName));
        return result;
    }

    @Override
    public List<K8sPodSnapshot> listPods(String namespace, String workload, String status, String keyword) {
        if (!apiClient.isCredentialAvailable()) {
            return List.of();
        }
        List<String> targets = resolveTargetNamespaces(namespace, listManagedNamespaces());
        String kw = normalizeKeyword(keyword);
        List<K8sPodSnapshot> result = new ArrayList<>();
        for (String ns : targets) {
            for (K8sPodSnapshot pod : loadPodsOnly(ns)) {
                if (StringUtils.hasText(workload) && !workload.trim().equals(pod.getWorkloadName())) {
                    continue;
                }
                if (StringUtils.hasText(status) && !matchesPodStatus(pod, status.trim())) {
                    continue;
                }
                if (kw != null && !containsIgnoreCase(pod.getName(), kw)
                        && !containsIgnoreCase(pod.getWorkloadName(), kw)
                        && !containsIgnoreCase(pod.getPodIp(), kw)
                        && !containsIgnoreCase(pod.getNodeName(), kw)) {
                    continue;
                }
                result.add(pod);
            }
        }
        result.sort(Comparator.comparing(K8sPodSnapshot::isReady)
                .thenComparing(Comparator.comparingInt(K8sPodSnapshot::getRestartCount).reversed())
                .thenComparing(K8sPodSnapshot::getNamespace)
                .thenComparing(K8sPodSnapshot::getName));
        return result;
    }

    @Override
    public K8sPodLogSnapshot getPodLogs(String namespace,
                                        String podName,
                                        String containerName,
                                        Integer tailLines,
                                        Integer sinceSeconds,
                                        boolean timestamps) {
        requireManagedNamespace(namespace);
        int requestedLines = tailLines == null || tailLines <= 0 ? properties.getDefaultTailLines() : tailLines;
        KubernetesHttpApiClient.LogPayload logPayload = apiClient.getPodLog(
                namespace, podName, containerName, requestedLines, sinceSeconds, timestamps);
        return K8sPodLogSnapshot.builder()
                .namespace(namespace)
                .podName(podName)
                .containerName(containerName)
                .tailLines(logPayload.tailLines())
                .sinceSeconds(sinceSeconds)
                .truncated(logPayload.truncated())
                .fetchedAt(Instant.now())
                .content(logPayload.content())
                .build();
    }

    @Override
    public List<K8sEventSnapshot> listEvents(String namespace,
                                             String type,
                                             String involvedKind,
                                             String involvedName,
                                             String keyword) {
        if (!apiClient.isCredentialAvailable()) {
            return List.of();
        }
        List<String> targets = resolveTargetNamespaces(namespace, listManagedNamespaces());
        String kw = normalizeKeyword(keyword);
        List<K8sEventSnapshot> result = new ArrayList<>();
        for (String ns : targets) {
            for (K8sEventSnapshot ev : loadEventsOnly(ns)) {
                if (StringUtils.hasText(type) && !type.trim().equalsIgnoreCase(ev.getType())) {
                    continue;
                }
                if (StringUtils.hasText(involvedKind) && !involvedKind.trim().equalsIgnoreCase(ev.getInvolvedKind())) {
                    continue;
                }
                if (StringUtils.hasText(involvedName) && !involvedName.trim().equals(ev.getInvolvedName())) {
                    continue;
                }
                if (kw != null && !containsIgnoreCase(ev.getMessage(), kw)
                        && !containsIgnoreCase(ev.getReason(), kw)
                        && !containsIgnoreCase(ev.getInvolvedName(), kw)) {
                    continue;
                }
                result.add(ev);
            }
        }
        result.sort(Comparator.comparing(K8sEventSnapshot::getLastTimestamp,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return result.stream().limit(300).toList();
    }

    @Override
    public List<K8sConfigMapSnapshot> listConfigMaps(String namespace, String keyword) {
        if (!apiClient.isCredentialAvailable()) {
            return List.of();
        }
        List<String> targets = resolveTargetNamespaces(namespace, listManagedNamespaces());
        String kw = normalizeKeyword(keyword);
        List<K8sConfigMapSnapshot> result = new ArrayList<>();
        for (String ns : targets) {
            JsonNode root = apiClient.getCachedList(ns, "/api/v1/namespaces/" + KubernetesHttpApiClient.encodeSegment(ns) + "/configmaps");
            for (JsonNode item : root.path("items")) {
                K8sConfigMapSnapshot cm = KubernetesResourceParser.parseConfigMap(item, false);
                if (kw != null && !containsIgnoreCase(cm.getName(), kw)
                        && cm.getDataKeys().stream().noneMatch(k -> containsIgnoreCase(k, kw))) {
                    continue;
                }
                result.add(cm);
            }
        }
        result.sort(Comparator.comparing(K8sConfigMapSnapshot::getNamespace)
                .thenComparing(K8sConfigMapSnapshot::getName));
        return result;
    }

    @Override
    public Optional<K8sConfigMapSnapshot> getConfigMap(String namespace, String name) {
        requireManagedNamespace(namespace);
        if (!apiClient.isCredentialAvailable()) {
            return Optional.empty();
        }
        String path = "/api/v1/namespaces/" + KubernetesHttpApiClient.encodeSegment(namespace)
                + "/configmaps/" + KubernetesHttpApiClient.encodeSegment(name);
        try {
            JsonNode node = apiClient.getResource(path);
            return Optional.of(KubernetesResourceParser.parseConfigMap(node, true));
        } catch (OrganizationApplicationException ex) {
            if (ex.failureType() == OrganizationFailureType.NOT_FOUND) {
                return Optional.empty();
            }
            throw ex;
        }
    }

    @Override
    public K8sOperationOutcome restartWorkload(String namespace, String kind, String name, String operator) {
        requireManagedNamespace(namespace);
        String plural = switch (kind == null ? "" : kind.trim().toLowerCase(Locale.ROOT)) {
            case "deployment", "deployments" -> "deployments";
            case "statefulset", "statefulsets" -> "statefulsets";
            default -> throw new OrganizationApplicationException(OrganizationFailureType.VALIDATION,
                    "K8S_UNSUPPORTED_RESTART_KIND", "Only Deployment or StatefulSet supports rolling restart");
        };
        String canonicalKind = "deployments".equals(plural) ? "Deployment" : "StatefulSet";
        Instant now = Instant.now();
        String eventId = UUID.randomUUID().toString().replace("-", "");
        String actor = StringUtils.hasText(operator) ? operator.trim() : "system";
        try {
            apiClient.patchWorkloadRestart(namespace, plural, name, now);
            String msg = "已注入滚动重启注解 restartedAt=" + now;
            recordK8sAudit(eventId, namespace, canonicalKind, name, name, actor, "K8S_ROLLOUT_RESTART",
                    "{\"restartedAt\":\"" + now + "\"}", true, null, now);
            return K8sOperationOutcome.builder()
                    .eventId(eventId)
                    .operationType("K8S_ROLLOUT_RESTART")
                    .namespace(namespace)
                    .kind(canonicalKind)
                    .name(name)
                    .targetName(name)
                    .operator(actor)
                    .occurredAt(now)
                    .success(true)
                    .message(msg)
                    .build();
        } catch (RuntimeException ex) {
            recordK8sAudit(eventId, namespace, canonicalKind, name, name, actor, "K8S_ROLLOUT_RESTART",
                    "{\"restartedAt\":\"" + now + "\"}", false, ex.getMessage(), now);
            throw ex;
        }
    }

    @Override
    public K8sOperationOutcome triggerCronJob(String namespace, String name, String operator) {
        requireManagedNamespace(namespace);
        Instant now = Instant.now();
        String suffix = Long.toString(now.getEpochSecond() % 100000L);
        String prefix = name.length() > 48 ? name.substring(0, 48) : name;
        String manualJobName = prefix + "-manual-" + suffix;
        String eventId = UUID.randomUUID().toString().replace("-", "");
        String actor = StringUtils.hasText(operator) ? operator.trim() : "system";
        try {
            apiClient.createJobFromCronJob(namespace, name, manualJobName);
            String msg = "已手动创建一次性任务 Job/" + manualJobName;
            recordK8sAudit(eventId, namespace, "CronJob", name, manualJobName, actor, "K8S_TRIGGER_CRONJOB",
                    "{\"jobName\":\"" + manualJobName + "\"}", true, null, now);
            return K8sOperationOutcome.builder()
                    .eventId(eventId)
                    .operationType("K8S_TRIGGER_CRONJOB")
                    .namespace(namespace)
                    .kind("CronJob")
                    .name(name)
                    .targetName(manualJobName)
                    .operator(actor)
                    .occurredAt(now)
                    .success(true)
                    .message(msg)
                    .build();
        } catch (RuntimeException ex) {
            recordK8sAudit(eventId, namespace, "CronJob", name, manualJobName, actor, "K8S_TRIGGER_CRONJOB",
                    "{\"jobName\":\"" + manualJobName + "\"}", false, ex.getMessage(), now);
            throw ex;
        }
    }

    private void recordK8sAudit(String eventId,
                                String namespace,
                                String kind,
                                String name,
                                String targetName,
                                String operator,
                                String operationType,
                                String payloadJson,
                                boolean success,
                                String errorMessage,
                                Instant occurredAt) {
        try {
            TraceContext trace = TraceContext.currentOrCreate();
            DtpAuditEventPO po = DtpAuditEventPO.builder()
                    .eventId(eventId)
                    .traceId(TraceContext.getTraceId())
                    .requestId(trace.requestId())
                    .appName("k8s:" + namespace)
                    .instanceId(kind + "/" + name)
                    .executorName(targetName)
                    .executorKind("KUBERNETES")
                    .operator(operator)
                    .operationType(operationType)
                    .payloadJson(payloadJson)
                    .subscriberCount(1L)
                    .success(success)
                    .errorMessage(errorMessage != null && errorMessage.length() > 1000
                            ? errorMessage.substring(0, 1000)
                            : errorMessage)
                    .occurredAt(occurredAt)
                    .build();
            auditRepository.save(po);
        } catch (RuntimeException ex) {
            log.warn("持久化 K8s 运维审计事件失败 eventId={} cause={}", eventId, ex.getMessage());
        }
    }

    private NamespaceBundle loadNamespaceBundle(String ns) {
        String enc = KubernetesHttpApiClient.encodeSegment(ns);
        Map<String, JsonNode> rsByUid = loadReplicaSetsByUid(ns, enc);
        List<K8sWorkloadSnapshot> workloads = loadWorkloadsOnly(ns);
        List<K8sPodSnapshot> pods = parsePods(apiClient.getCachedList(ns, "/api/v1/namespaces/" + enc + "/pods"), rsByUid);
        Map<String, K8sPodSnapshot> podsByUid = new LinkedHashMap<>();
        for (K8sPodSnapshot p : pods) {
            podsByUid.put(p.getUid(), p);
        }
        List<K8sServiceSnapshot> services = parseServices(ns, enc, podsByUid);
        List<K8sEventSnapshot> events = loadEventsOnly(ns);
        List<K8sConfigMapSnapshot> cms = new ArrayList<>();
        JsonNode cmRoot = listOptional(ns, "/api/v1/namespaces/" + enc + "/configmaps");
        if (cmRoot != null) {
            for (JsonNode item : cmRoot.path("items")) {
                cms.add(KubernetesResourceParser.parseConfigMap(item, false));
            }
        }
        return new NamespaceBundle(workloads, pods, services, events, cms, rsByUid);
    }

    private List<K8sWorkloadSnapshot> loadWorkloadsOnly(String ns) {
        String enc = KubernetesHttpApiClient.encodeSegment(ns);
        List<K8sWorkloadSnapshot> workloads = new ArrayList<>();
        JsonNode deploys = listOptional(ns, "/apis/apps/v1/namespaces/" + enc + "/deployments");
        if (deploys != null) {
            deploys.path("items").forEach(i -> workloads.add(KubernetesResourceParser.parseWorkload("Deployment", i)));
        }
        JsonNode sts = listOptional(ns, "/apis/apps/v1/namespaces/" + enc + "/statefulsets");
        if (sts != null) {
            sts.path("items").forEach(i -> workloads.add(KubernetesResourceParser.parseWorkload("StatefulSet", i)));
        }
        JsonNode cronJobs = listOptional(ns, "/apis/batch/v1/namespaces/" + enc + "/cronjobs");
        if (cronJobs != null) {
            cronJobs.path("items").forEach(i -> workloads.add(KubernetesResourceParser.parseWorkload("CronJob", i)));
        }
        JsonNode jobs = listOptional(ns, "/apis/batch/v1/namespaces/" + enc + "/jobs");
        if (jobs != null) {
            jobs.path("items").forEach(i -> workloads.add(KubernetesResourceParser.parseWorkload("Job", i)));
        }
        return workloads;
    }

    private List<K8sPodSnapshot> loadPodsOnly(String ns) {
        String enc = KubernetesHttpApiClient.encodeSegment(ns);
        Map<String, JsonNode> rsByUid = loadReplicaSetsByUid(ns, enc);
        return parsePods(apiClient.getCachedList(ns, "/api/v1/namespaces/" + enc + "/pods"), rsByUid);
    }

    private NamespaceBundle loadServicesAndPodsOnly(String ns) {
        String enc = KubernetesHttpApiClient.encodeSegment(ns);
        Map<String, JsonNode> rsByUid = loadReplicaSetsByUid(ns, enc);
        List<K8sPodSnapshot> pods = parsePods(apiClient.getCachedList(ns, "/api/v1/namespaces/" + enc + "/pods"), rsByUid);
        Map<String, K8sPodSnapshot> podsByUid = new LinkedHashMap<>();
        pods.forEach(p -> podsByUid.put(p.getUid(), p));
        List<K8sServiceSnapshot> services = parseServices(ns, enc, podsByUid);
        return new NamespaceBundle(List.of(), pods, services, List.of(), List.of(), rsByUid);
    }

    private List<K8sEventSnapshot> loadEventsOnly(String ns) {
        String enc = KubernetesHttpApiClient.encodeSegment(ns);
        JsonNode evRoot = listOptional(ns, "/api/v1/namespaces/" + enc + "/events");
        if (evRoot == null) {
            return List.of();
        }
        List<K8sEventSnapshot> events = new ArrayList<>();
        for (JsonNode item : evRoot.path("items")) {
            events.add(KubernetesResourceParser.parseEvent(item));
        }
        events.sort(Comparator.comparing(K8sEventSnapshot::getLastTimestamp,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return events;
    }

    private Map<String, JsonNode> loadReplicaSetsByUid(String ns, String enc) {
        Map<String, JsonNode> rsByUid = new LinkedHashMap<>();
        JsonNode rsRoot = listOptional(ns, "/apis/apps/v1/namespaces/" + enc + "/replicasets");
        if (rsRoot != null) {
            for (JsonNode rs : rsRoot.path("items")) {
                String uid = KubernetesResourceParser.text(rs.path("metadata"), "uid");
                if (!uid.isEmpty()) {
                    rsByUid.put(uid, rs);
                }
            }
        }
        return rsByUid;
    }

    private List<K8sPodSnapshot> parsePods(JsonNode podRoot, Map<String, JsonNode> rsByUid) {
        List<K8sPodSnapshot> pods = new ArrayList<>();
        for (JsonNode item : podRoot.path("items")) {
            pods.add(KubernetesResourceParser.parsePod(item, rsByUid));
        }
        return pods;
    }

    private List<K8sServiceSnapshot> parseServices(String ns, String enc, Map<String, K8sPodSnapshot> podsByUid) {
        JsonNode svcRoot = apiClient.getCachedList(ns, "/api/v1/namespaces/" + enc + "/services");
        JsonNode sliceRoot = listOptional(ns, "/apis/discovery.k8s.io/v1/namespaces/" + enc + "/endpointslices");
        List<JsonNode> slices = new ArrayList<>();
        if (sliceRoot != null) {
            sliceRoot.path("items").forEach(slices::add);
        }
        List<K8sServiceSnapshot> services = new ArrayList<>();
        for (JsonNode item : svcRoot.path("items")) {
            services.add(KubernetesResourceParser.parseService(
                    item, slices, podsByUid, properties.getDefaultBizCode(), properties.getDefaultEnv()));
        }
        return services;
    }

    private JsonNode listOptional(String ns, String path) {
        try {
            return apiClient.getCachedList(ns, path);
        } catch (OrganizationApplicationException ex) {
            if (ex.failureType() == OrganizationFailureType.FORBIDDEN || ex.failureType() == OrganizationFailureType.NOT_FOUND) {
                log.debug("Optional K8s resource skipped path={} reason={}", path, ex.getMessage());
                return null;
            }
            throw ex;
        }
    }

    private List<String> resolveTargetNamespaces(String requested, List<String> managed) {
        if (!StringUtils.hasText(requested) || "ALL".equalsIgnoreCase(requested.trim())) {
            return managed;
        }
        String trimmed = requested.trim();
        requireManagedNamespace(trimmed);
        return List.of(trimmed);
    }

    private void requireManagedNamespace(String namespace) {
        if (!StringUtils.hasText(namespace) || !listManagedNamespaces().contains(namespace.trim())) {
            throw new OrganizationApplicationException(OrganizationFailureType.VALIDATION,
                    "K8S_NAMESPACE_UNMANAGED", "Namespace is not in managed Tianxuan K8s scope: " + namespace);
        }
    }

    private static boolean matchesPodStatus(K8sPodSnapshot pod, String filter) {
        return switch (filter.toUpperCase(Locale.ROOT)) {
            case "READY" -> pod.isReady() && "Running".equalsIgnoreCase(pod.getPhase());
            case "NOT_READY", "ABNORMAL" -> (!pod.isReady() && !"Succeeded".equalsIgnoreCase(pod.getPhase()))
                    || "Failed".equalsIgnoreCase(pod.getPhase())
                    || "Pending".equalsIgnoreCase(pod.getPhase());
            case "RESTARTED" -> pod.getRestartCount() > 0;
            default -> filter.equalsIgnoreCase(pod.getPhase());
        };
    }

    private static String normalizeKeyword(String keyword) {
        return StringUtils.hasText(keyword) ? keyword.trim().toLowerCase(Locale.ROOT) : null;
    }

    private static boolean containsIgnoreCase(String value, String lowerKeyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerKeyword);
    }

    private record NamespaceBundle(
            List<K8sWorkloadSnapshot> workloads,
            List<K8sPodSnapshot> pods,
            List<K8sServiceSnapshot> services,
            List<K8sEventSnapshot> events,
            List<K8sConfigMapSnapshot> configMaps,
            Map<String, JsonNode> replicaSetsByUid
    ) {
    }
}
