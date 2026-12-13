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
 * Read-only Kubernetes ConfigMap summary/detail (Secrets are strictly excluded by RBAC and design).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sConfigMapSnapshot {

    private String namespace;
    private String name;
    private String uid;
    private boolean immutable;
    private List<String> dataKeys;
    private long dataSizeBytes;
    private Map<String, String> labels;
    private Map<String, String> data;
    private Instant createdAt;
}
