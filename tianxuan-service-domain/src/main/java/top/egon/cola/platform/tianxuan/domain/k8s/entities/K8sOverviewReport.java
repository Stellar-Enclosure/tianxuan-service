package top.egon.cola.platform.tianxuan.domain.k8s.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;
import java.util.List;

/**
 * Aggregated Kubernetes runtime overview report for managed cluster namespaces.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sOverviewReport {

    private boolean connected;
    private String connectionMessage;
    private String clusterId;
    private List<String> managedNamespaces;
    private String selectedNamespace;
    private Instant observedAt;

    private int totalDeployments;
    private int readyDeployments;
    private int totalStatefulSets;
    private int readyStatefulSets;
    private int totalJobs;
    private int totalCronJobs;

    private int totalPods;
    private int runningReadyPods;
    private int runningNotReadyPods;
    private int pendingPods;
    private int failedPods;
    private int succeededPods;
    private long totalRestarts;

    private int totalServices;
    private int healthyServices;
    private int degradedServices;
    private int totalEndpoints;
    private int readyEndpoints;

    private int totalConfigMaps;
    private int warningEventCount;
    private int normalEventCount;

    private long cpuRequestMillis;
    private long cpuLimitMillis;
    private long memoryRequestBytes;
    private long memoryLimitBytes;

    private List<K8sNamespaceSummary> namespaceBreakdown;
    private List<K8sAnomalyItem> anomalies;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Accessors(chain = true)
    public static class K8sNamespaceSummary {
        private String namespace;
        private int workloadCount;
        private int readyWorkloadCount;
        private int podCount;
        private int readyPodCount;
        private int abnormalPodCount;
        private int serviceCount;
        private int readyEndpointCount;
        private int warningEventCount;
        private long totalRestarts;
        private long cpuRequestMillis;
        private long cpuLimitMillis;
        private long memoryRequestBytes;
        private long memoryLimitBytes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Accessors(chain = true)
    public static class K8sAnomalyItem {
        private String namespace;
        private String kind;
        private String name;
        private String severity;
        private String reason;
        private String detail;
        private int restartCount;
        private Instant observedAt;
    }
}
