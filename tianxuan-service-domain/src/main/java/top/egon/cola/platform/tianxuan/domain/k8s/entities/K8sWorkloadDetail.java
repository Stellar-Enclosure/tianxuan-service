package top.egon.cola.platform.tianxuan.domain.k8s.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;
import java.util.List;

/**
 * Expanded detail of a Kubernetes Workload including ReplicaSet revision history, Pods, and recent Events.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sWorkloadDetail {

    private K8sWorkloadSnapshot workload;
    private List<K8sReplicaSetSummary> replicaSets;
    private List<K8sPodSnapshot> pods;
    private List<K8sEventSnapshot> events;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Accessors(chain = true)
    public static class K8sReplicaSetSummary {
        private String name;
        private String revision;
        private int replicas;
        private int readyReplicas;
        private String primaryImage;
        private Instant createdAt;
    }
}
