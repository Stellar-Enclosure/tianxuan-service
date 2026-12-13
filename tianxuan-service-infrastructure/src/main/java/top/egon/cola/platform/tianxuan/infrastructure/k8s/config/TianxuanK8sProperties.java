package top.egon.cola.platform.tianxuan.infrastructure.k8s.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Configuration properties for Tianxuan direct Kubernetes API runtime observation and operations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@Builder
@ConfigurationProperties(prefix = "tianxuan.k8s", ignoreInvalidFields = true)
public class TianxuanK8sProperties {

    @Builder.Default
    private boolean enabled = true;

    @Builder.Default
    private String clusterId = "pveprod";

    @Builder.Default
    private String apiServer = "https://kubernetes.default.svc";

    @Builder.Default
    private String caFile = "/var/run/stellar/kube/ca.crt";

    @Builder.Default
    private String tokenFile = "/var/run/stellar/kube/token";

    @Builder.Default
    private List<String> managedNamespaces = new ArrayList<>(List.of("ziwei-test", "data-test"));

    @Builder.Default
    private String defaultBizCode = "ziwei";

    @Builder.Default
    private String defaultEnv = "test";

    @Builder.Default
    private Duration requestTimeout = Duration.ofSeconds(5);

    @Builder.Default
    private Duration cacheTtl = Duration.ofSeconds(3);

    @Builder.Default
    private int maxTailLines = 2000;

    @Builder.Default
    private int defaultTailLines = 300;

    @Builder.Default
    private int maxLogBytes = 524288;
}
