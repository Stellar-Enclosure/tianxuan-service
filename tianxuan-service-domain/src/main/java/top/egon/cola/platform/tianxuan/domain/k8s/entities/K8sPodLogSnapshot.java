package top.egon.cola.platform.tianxuan.domain.k8s.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;

/**
 * Bounded Kubernetes Pod container log payload.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sPodLogSnapshot {

    private String namespace;
    private String podName;
    private String containerName;
    private int tailLines;
    private Integer sinceSeconds;
    private boolean truncated;
    private Instant fetchedAt;
    private String content;
}
