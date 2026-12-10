package top.egon.cola.platform.tianxuan.infrastructure.dtp.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuration properties for Tianxuan DTP Redis control plane and Prometheus/Grafana observability integration.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@Builder
@ConfigurationProperties(prefix = "tianxuan.dtp", ignoreInvalidFields = true)
public class TianxuanDtpProperties {

    @Builder.Default
    private Redis redis = new Redis();

    @Builder.Default
    private Observability observability = new Observability();

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Accessors(chain = true)
    @Builder
    public static class Redis {
        @Builder.Default
        private boolean enabled = true;
        @Builder.Default
        private boolean ssl = false;
        @Builder.Default
        private boolean cluster = false;
        @Builder.Default
        private String host = "127.0.0.1";
        @Builder.Default
        private int port = 6379;
        private String username;
        @ToString.Exclude
        private String password;
        @Builder.Default
        private int database = 0;
        @Builder.Default
        private int poolSize = 16;
        @Builder.Default
        private int minIdleSize = 4;
        @Builder.Default
        private int idleTimeout = 30000;
        @Builder.Default
        private int connectTimeout = 5000;
        @Builder.Default
        private int retryAttempts = 3;
        @Builder.Default
        private int retryInterval = 1000;
        @Builder.Default
        private int pingInterval = 60000;
        @Builder.Default
        private boolean keepAlive = true;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Accessors(chain = true)
    @Builder
    public static class Observability {
        @Builder.Default
        private boolean prometheusEnabled = false;
        private String prometheusBaseUrl;
        private String grafanaTraceUrlTemplate;
        @Builder.Default
        private Duration queryTimeout = Duration.ofSeconds(5);
        @Builder.Default
        private String defaultRange = "1h";
        @Builder.Default
        private String defaultStep = "30s";
    }
}
