package top.egon.cola.platform.tianxuan.infrastructure.k8s.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import top.egon.cola.platform.tianxuan.infrastructure.k8s.client.KubernetesHttpApiClient;

/**
 * Infrastructure beans connecting Tianxuan directly to the Kubernetes API server.
 */
@Configuration(value = "tianxuanK8sInfrastructureConfig", proxyBeanMethods = false)
@EnableConfigurationProperties(TianxuanK8sProperties.class)
public class TianxuanK8sInfrastructureConfig {

    @Bean("kubernetesHttpApiClient")
    @ConditionalOnMissingBean(name = "kubernetesHttpApiClient")
    public KubernetesHttpApiClient kubernetesHttpApiClient(
            TianxuanK8sProperties properties,
            @Qualifier("jacksonObjectMapper") ObjectMapper objectMapper) {
        return new KubernetesHttpApiClient(properties, objectMapper);
    }
}
