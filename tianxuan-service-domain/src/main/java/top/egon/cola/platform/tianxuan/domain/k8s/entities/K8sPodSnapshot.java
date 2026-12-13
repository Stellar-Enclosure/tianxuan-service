package top.egon.cola.platform.tianxuan.domain.k8s.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Snapshot of a Kubernetes Pod including init/main container statuses, termination reasons, and node placement.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sPodSnapshot {

    private String namespace;
    private String name;
    private String uid;
    private String workloadKind;
    private String workloadName;
    private String appName;
    private String phase;
    private boolean ready;
    private int readyContainers;
    private int totalContainers;
    private int restartCount;
    private String lastTerminationReason;
    private Integer lastExitCode;
    private String podIp;
    private String nodeName;
    private String qosClass;
    private String serviceAccountName;
    private Instant createdAt;
    private Instant startedAt;
    private Map<String, String> labels;
    private Map<String, Boolean> conditions;
    private List<K8sContainerSnapshot> initContainers;
    private List<K8sContainerSnapshot> containers;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Accessors(chain = true)
    public static class K8sContainerSnapshot {
        private String name;
        private String image;
        private boolean ready;
        private String state;
        private String reason;
        private String message;
        private int restartCount;
        private String lastTerminationReason;
        private Integer lastExitCode;
        private long cpuRequestMillis;
        private long cpuLimitMillis;
        private long memoryRequestBytes;
        private long memoryLimitBytes;
        private Instant startedAt;
    }
}
