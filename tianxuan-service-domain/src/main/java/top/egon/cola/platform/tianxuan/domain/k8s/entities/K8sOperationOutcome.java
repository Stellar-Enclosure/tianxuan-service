package top.egon.cola.platform.tianxuan.domain.k8s.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;

/**
 * Outcome of a controlled GitOps-compatible Kubernetes operational action (rolling restart or manual CronJob trigger).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sOperationOutcome {

    private String eventId;
    private String operationType;
    private String namespace;
    private String kind;
    private String name;
    private String targetName;
    private String operator;
    private Instant occurredAt;
    private boolean success;
    private String message;
}
