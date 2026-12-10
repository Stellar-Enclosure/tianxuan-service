package top.egon.cola.platform.tianxuan.infrastructure.dtp.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import top.egon.cola.component.dtp.registry.IRegistry;
import top.egon.cola.component.dtp.registry.redis.DtpRedisCodecFactory;
import top.egon.cola.component.dtp.registry.redis.RedisRegistry;

import java.time.Duration;

/**
 * Infrastructure beans connecting Tianxuan to the DTP Redis control plane and Prometheus/Mimir query API.
 */
@Configuration(value = "tianxuanDtpInfrastructureConfig", proxyBeanMethods = false)
@EnableConfigurationProperties(TianxuanDtpProperties.class)
public class TianxuanDtpInfrastructureConfig {

    @Bean("tianxuanDtpRedissonClient")
    @ConditionalOnMissingBean(name = "tianxuanDtpRedissonClient")
    @ConditionalOnProperty(prefix = "tianxuan.dtp.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
    public RedissonClient tianxuanDtpRedissonClient(TianxuanDtpProperties properties) {
        TianxuanDtpProperties.Redis redis = properties.getRedis();
        String scheme = redis.isSsl() ? "rediss://" : "redis://";
        String address = scheme + redis.getHost() + ":" + redis.getPort();
        Config config;
        if (redis.isCluster()) {
            config = new Config();
            config.setCodec(DtpRedisCodecFactory.createCodec());
            org.redisson.config.ClusterServersConfig clusterConfig = config.useClusterServers()
                    .addNodeAddress(address)
                    .setMasterConnectionPoolSize(redis.getPoolSize())
                    .setMasterConnectionMinimumIdleSize(redis.getMinIdleSize())
                    .setSlaveConnectionPoolSize(redis.getPoolSize())
                    .setSlaveConnectionMinimumIdleSize(redis.getMinIdleSize())
                    .setIdleConnectionTimeout(redis.getIdleTimeout())
                    .setConnectTimeout(redis.getConnectTimeout())
                    .setRetryAttempts(redis.getRetryAttempts())
                    .setRetryInterval(redis.getRetryInterval())
                    .setPingConnectionInterval(redis.getPingInterval())
                    .setKeepAlive(redis.isKeepAlive());
            if (StringUtils.hasText(redis.getUsername())) {
                clusterConfig.setUsername(redis.getUsername());
            }
            if (StringUtils.hasText(redis.getPassword())) {
                clusterConfig.setPassword(redis.getPassword());
            }
        } else {
            config = DtpRedisCodecFactory.createSingleServerConfig(
                    redis.getHost(),
                    redis.getPort(),
                    redis.getPassword(),
                    redis.getDatabase(),
                    redis.getPoolSize(),
                    redis.getMinIdleSize(),
                    redis.getIdleTimeout(),
                    redis.getConnectTimeout(),
                    redis.getRetryAttempts(),
                    redis.getRetryInterval(),
                    redis.getPingInterval(),
                    redis.isKeepAlive()
            );
            config.useSingleServer().setAddress(address);
            if (StringUtils.hasText(redis.getUsername())) {
                config.useSingleServer().setUsername(redis.getUsername());
            }
        }
        return Redisson.create(config);
    }

    @Bean("tianxuanDtpRegistry")
    @ConditionalOnMissingBean(name = "tianxuanDtpRegistry")
    public IRegistry tianxuanDtpRegistry(
            @Qualifier("tianxuanDtpRedissonClient") ObjectProvider<RedissonClient> redissonProvider) {
        RedissonClient client = redissonProvider.getIfAvailable();
        if (client == null) {
            return new NoOpDtpRegistry();
        }
        return new RedisRegistry(client);
    }

    @Bean("tianxuanPrometheusRestClient")
    @ConditionalOnMissingBean(name = "tianxuanPrometheusRestClient")
    public RestClient tianxuanPrometheusRestClient(TianxuanDtpProperties properties) {
        Duration timeout = properties.getObservability().getQueryTimeout();
        int timeoutMs = timeout == null ? 5000 : Math.toIntExact(Math.max(1000L, timeout.toMillis()));
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        RestClient.Builder builder = RestClient.builder().requestFactory(factory);
        if (StringUtils.hasText(properties.getObservability().getPrometheusBaseUrl())) {
            builder.baseUrl(properties.getObservability().getPrometheusBaseUrl());
        }
        return builder.build();
    }

    private static final class NoOpDtpRegistry implements IRegistry {
        @Override
        public void reportSnapshot(top.egon.cola.component.dtp.domain.model.entity.ExecutorSnapshot snapshot) {
        }

        @Override
        public void reportSnapshots(java.util.List<top.egon.cola.component.dtp.domain.model.entity.ExecutorSnapshot> snapshots) {
        }

        @Override
        public java.util.List<top.egon.cola.component.dtp.domain.model.entity.ExecutorSnapshot> querySnapshots(String appName, String instanceId) {
            return java.util.List.of();
        }

        @Override
        public top.egon.cola.component.dtp.domain.model.entity.ExecutorSnapshot querySnapshot(String appName, String instanceId, String executorName) {
            return null;
        }

        @Override
        public void publishConfigChange(top.egon.cola.component.dtp.registry.model.DtpConfigChangeMessage message) {
        }

        @Override
        public long publishConfigChangeWithResult(top.egon.cola.component.dtp.registry.model.DtpConfigChangeMessage message) {
            return 0L;
        }

        @Override
        public void recordAuditEvent(top.egon.cola.component.dtp.registry.model.DtpAuditEvent event) {
        }

        @Override
        public java.util.List<top.egon.cola.component.dtp.registry.model.DtpAuditEvent> queryAuditEvents(String appName, String date) {
            return java.util.List.of();
        }
    }
}
