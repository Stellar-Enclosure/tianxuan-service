package top.egon.cola.platform.tianxuan.domain.k8s.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;

/**
 * Snapshot of a Kubernetes cluster/namespace Event (Normal / Warning).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sEventSnapshot {

    private String namespace;
    private String name;
    private String type;
    private String reason;
    private String message;
    private String involvedKind;
    private String involvedName;
    private int count;
    private String source;
    private Instant firstTimestamp;
    private Instant lastTimestamp;
}
