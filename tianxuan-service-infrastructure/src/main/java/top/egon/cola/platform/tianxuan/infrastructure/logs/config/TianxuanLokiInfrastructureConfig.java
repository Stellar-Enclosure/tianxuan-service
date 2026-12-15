package top.egon.cola.platform.tianxuan.infrastructure.logs.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import top.egon.cola.platform.tianxuan.infrastructure.logs.client.LokiHttpApiClient;

/**
 * Infrastructure beans connecting Tianxuan to the internal Grafana Loki query endpoint.
 */
@Configuration(value = "tianxuanLokiInfrastructureConfig", proxyBeanMethods = false)
@EnableConfigurationProperties(TianxuanLokiProperties.class)
public class TianxuanLokiInfrastructureConfig {

    @Bean("lokiHttpApiClient")
    @ConditionalOnMissingBean(name = "lokiHttpApiClient")
    public LokiHttpApiClient lokiHttpApiClient(
            TianxuanLokiProperties properties,
            @Qualifier("jacksonObjectMapper") ObjectMapper objectMapper) {
        return new LokiHttpApiClient(properties, objectMapper);
    }
}
