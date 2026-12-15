package top.egon.cola.platform.tianxuan.infrastructure.logs.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuration properties for Tianxuan read-only Grafana Loki unified system log gateway.
 */
@Data
@ConfigurationProperties(prefix = "tianxuan.logs")
public class TianxuanLokiProperties {

    private boolean lokiEnabled = true;

    private String lokiBaseUrl = "http://loki.observability.svc.cluster.local:3100";

    private Duration connectTimeout = Duration.ofSeconds(2);

    private Duration queryTimeout = Duration.ofSeconds(8);

    private int defaultLimit = 200;

    private int maxLimit = 1000;

    private int defaultLookbackMinutes = 60;

    private int maxLookbackMinutes = 20160;
}
