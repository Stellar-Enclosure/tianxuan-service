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
 * Dynamic Kubernetes Service & EndpointSlice discovery view replacing static UID/SHA256 bindings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class K8sServiceSnapshot {

    private String namespace;
    private String name;
    private String uid;
    private String bizCode;
    private String appCode;
    private String env;
    private String serviceType;
    private String clusterIp;
    private Map<String, String> selector;
    private Map<String, String> labels;
    private List<K8sServicePort> ports;
    private List<K8sEndpointItem> endpoints;
    private int totalEndpoints;
    private int readyEndpoints;
    private boolean healthy;
    private Instant createdAt;
    private Instant observedAt;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Accessors(chain = true)
    public static class K8sServicePort {
        private String name;
        private String protocol;
        private String appProtocol;
        private int port;
        private String targetPort;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Accessors(chain = true)
    public static class K8sEndpointItem {
        private String podName;
        private String podUid;
        private String podIp;
        private String nodeName;
        private int port;
        private String portName;
        private String protocol;
        private boolean ready;
        private boolean serving;
        private boolean terminating;
    }
}
