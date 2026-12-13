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
 * Snapshot of a Kubernetes Workload (Deployment, StatefulSet, Job, or CronJob).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sWorkloadSnapshot {

    private String namespace;
    private String kind;
    private String name;
    private String uid;
    private String appName;
    private String partOf;
    private String release;

    private int replicas;
    private int readyReplicas;
    private int updatedReplicas;
    private int availableReplicas;

    private String schedule;
    private Boolean suspended;
    private Instant lastScheduleTime;
    private Integer completions;
    private Integer succeeded;
    private Integer failed;

    private List<String> images;
    private String primaryImage;
    private String imageDigest;

    private long cpuRequestMillis;
    private long cpuLimitMillis;
    private long memoryRequestBytes;
    private long memoryLimitBytes;

    private List<String> configMapRefs;
    private Map<String, String> labels;
    private String restartedAt;
    private Instant createdAt;
    private boolean healthy;
    private String statusReason;
}
