package top.egon.cola.platform.tianxuan.domain.logs.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Dynamic filter facets discovered from Loki labels and cluster topology for the System Runtime Logs center.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemLogFacetSnapshot {

    private boolean lokiConnected;
    private String statusMessage;
    private Instant observedAt;

    private List<String> namespaces;
    private List<String> pods;
    private List<String> containers;

    private List<String> hosts;
    private List<String> platformServices;
    private List<String> middlewareNamespaces;

    private List<String> cephNodes;
    private List<String> cephDaemons;

    private List<String> osK8sNodes;
    private List<String> osExternalHosts;
    private List<String> osUnits;
}
