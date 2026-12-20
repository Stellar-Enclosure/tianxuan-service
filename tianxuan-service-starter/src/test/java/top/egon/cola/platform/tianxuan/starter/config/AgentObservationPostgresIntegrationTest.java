package top.egon.cola.platform.tianxuan.starter.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusInnerInterceptorAutoConfiguration;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mybatis.spring.annotation.MapperScannerRegistrar;
import org.postgresql.ds.PGSimpleDataSource;
import org.slf4j.MDC;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import top.egon.cola.component.common.id.autoconfigure.IdGeneratorAutoConfiguration;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusAutoConfiguration;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaShardingAutoConfiguration;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthAutoConfiguration;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanCompiledScopeVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.platform.tianxuan.adapter.agent.controller.AgentObservationController;
import top.egon.cola.platform.tianxuan.adapter.config.NativeRpcConfiguration;
import top.egon.cola.platform.tianxuan.adapter.filter.OrganizationAuthContextFilter;
import top.egon.cola.platform.tianxuan.application.agent.AgentObservationManage;
import top.egon.cola.platform.tianxuan.application.agent.executor.command.AgentObservationIngestCmdExe;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.infrastructure.agent.converter.AgentObservationEventConverter;
import top.egon.cola.platform.tianxuan.infrastructure.agent.repo.TianxuanAgentObservationEventsRepository;
import top.egon.cola.platform.tianxuan.infrastructure.agent.service.impl.AgentObservationDomainServiceImpl;
import top.egon.cola.platform.tianxuan.starter.OrganizationApplication;

/**
 * Opt-in integration test using an isolated local PostgreSQL instance. Create the three empty databases
 * stellar_observation_it_master, stellar_observation_it_shard0, stellar_observation_it_shard1 with trust
 * authentication for the local OS user, then set -Dstellar.tianxuan.observation.pg.port to its loopback port.
 * The test runs the actual database migrations, mapper scanner and MP-SDJ interceptor stack.
 */
@EnabledIfSystemProperty(named = "stellar.tianxuan.observation.pg.port", matches = "[0-9]+")
class AgentObservationPostgresIntegrationTest {
    private static final String MP = "egon.cola.component.mybatis-plus.";
    private static final String MENU = "tianxuan.page.agent-observations";
    private static final String CONTENT = "tianxuan:agent:content";
    private static final String SERVICE = "client:tianji-agent-m2m";
    private static final String[] DATA_SOURCES = {"master_data", "shard_0", "shard_1"};
    private static final String[] DATABASES = {
        "stellar_observation_it_master", "stellar_observation_it_shard0", "stellar_observation_it_shard1"
    };

    @Test
    void persistsReplayAndOutOfOrderEventsAndReadsPermissionScopedContent() throws Exception {
        int port = Integer.parseInt(System.getProperty("stellar.tianxuan.observation.pg.port"));
        migrate(port, DATABASES[0], "V20261220_001__init_agent_observation_events.sql");
        for (int i = 1; i < DATABASES.length; i++) {
            migrate(port, DATABASES[i], "V20261214_001__shard_tianxuan_dtp_audit_events.sql");
        }
        String runId = "probe-" + UUID.randomUUID();
        try {
            new WebApplicationContextRunner()
                    .withInitializer(context -> new MapperScannerRegistrar().registerBeanDefinitions(
                            AnnotationMetadata.introspect(OrganizationApplication.class), (BeanDefinitionRegistry) context))
                    .withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class, Jackson2AutoConfiguration.class,
                            SecurityAutoConfiguration.class, ServletWebSecurityAutoConfiguration.class,
                            ValidationAutoConfiguration.class, TianquanAuthAutoConfiguration.class,
                            IdGeneratorAutoConfiguration.class, EgonColaMybatisPlusAutoConfiguration.class,
                            EgonColaShardingAutoConfiguration.class, MybatisPlusAutoConfiguration.class,
                            MybatisPlusInnerInterceptorAutoConfiguration.class,
                            DataSourceTransactionManagerAutoConfiguration.class, TransactionAutoConfiguration.class))
                    .withUserConfiguration(ProbeConfig.class, OrganizationJacksonConfig.class,
                            InternalOpsSecurityConfiguration.class, OrganizationAuthContextFilter.class,
                            NativeRpcConfiguration.class)
                    .withPropertyValues(properties(port))
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(AopUtils.isAopProxy(context.getBean(AgentObservationIngestCmdExe.class))).isTrue();
                        var controller = context.getBean(AgentObservationController.class);
                        ingest(controller, runId);
                        verifyRead(controller, runId, false);
                        verifyRead(controller, runId, true);
                        verifyTenantIsolation(controller, runId);
                    });
            verifyPhysicalRows(port, runId);
        } finally {
            try (var conn = physical(port, DATABASES[0]).getConnection();
                    var delete = conn.prepareStatement("DELETE FROM tianxuan_agent_observation_events WHERE run_id = ?")) {
                delete.setString(1, runId);
                delete.executeUpdate();
            }
        }
    }

    private static void ingest(AgentObservationController controller, String runId) {
        var start = event(runId, "start", 1, "START", "RUNNING", Map.of("userInput", "local probe", "token", "sentinel"));
        var end = event(runId, "end", 2, "END", "COMPLETED", Map.of("answer", "local completion"));
        withActor(TianquanMeDataScopeVO.serviceAll(2, "test1", "tianji-agent-m2m"), SERVICE, "ingest", () -> {
            assertThat(controller.ingest(end).getStatusCode().value()).isEqualTo(204);
            assertThat(controller.ingest(start).getStatusCode().value()).isEqualTo(204);
            assertThat(controller.ingest(start).getStatusCode().value()).isEqualTo(204);
            assertThatThrownBy(() -> controller.ingest(event(runId, "start", 1, "START", "RUNNING", Map.of("userInput", "different"))))
                    .isInstanceOf(OrganizationApplicationException.class).hasMessageContaining("different content");
        });
    }

    private static void verifyRead(AgentObservationController controller, String runId, boolean content) {
        withActor(user(2, content), "user:101", "read", () -> {
            var detail = controller.detail(runId, true).getBody();
            assertThat(detail.events()).hasSize(2);
            assertThat(detail.run().status()).isEqualTo("COMPLETED");
            assertThat(detail.contentIncluded()).isEqualTo(content);
            if (content) {
                assertThat(detail.events().getFirst().content())
                        .containsEntry("userInput", "local probe").containsEntry("token", "[REDACTED]");
            } else {
                assertThat(detail.events()).allMatch(event -> event.content() == null);
            }
            var query = AgentObservationQuery.builder().runId(runId).build();
            assertThat(controller.listRuns(query).getBody().records()).hasSize(1);
            var summary = controller.summarize(query).getBody();
            assertThat(summary.totalRuns()).isEqualTo(1);
            assertThat(summary.completedRuns()).isEqualTo(1);
            assertThat(summary.p95DurationMs()).isEqualTo(100L);
        });
    }

    private static void verifyTenantIsolation(AgentObservationController controller, String runId) {
        withActor(user(3, true), "user:101", "read", () -> {
            assertThatThrownBy(() -> controller.detail(runId, true))
                    .isInstanceOf(OrganizationApplicationException.class).hasMessageContaining("run not found");
            assertThat(controller.listRuns(AgentObservationQuery.builder().runId(runId).build()).getBody().records())
                    .isEmpty();
        });
    }

    private static void verifyPhysicalRows(int port, String runId) throws Exception {
        try (var conn = physical(port, DATABASES[0]).getConnection();
                var select = conn.prepareStatement("""
                    SELECT id, tenant_id, org_id, dept_id, create_user_id, create_time, update_user_id, update_time, version, deleted_at
                    FROM tianxuan_agent_observation_events WHERE tenant_id = 2 AND run_id = ?
                    """)) {
            select.setString(1, runId);
            try (var rows = select.executeQuery()) {
                int count = 0;
                while (rows.next()) {
                    count++;
                    assertThat(rows.getLong("id")).isPositive();
                    assertThat(rows.getLong("org_id")).isEqualTo(11L);
                    assertThat(rows.getLong("dept_id")).isEqualTo(12L);
                    assertThat(rows.getString("create_user_id")).isEqualTo(SERVICE);
                    assertThat(rows.getString("update_user_id")).isEqualTo(SERVICE);
                    assertThat(rows.getObject("create_time")).isNotNull();
                    assertThat(rows.getObject("update_time")).isNotNull();
                    assertThat(rows.getLong("version")).isZero();
                    assertThat(rows.getObject("deleted_at")).isNull();
                }
                assertThat(count).isEqualTo(2);
            }
        }
    }

    private static void withActor(TianquanMeDataScopeVO actor, String principal, String permission, Runnable action) {
        try (var ignored = TianquanDataScopeContext.openActor(actor);
                var tenant = MDC.putCloseable("tenantId", String.valueOf(actor.tenantId()));
                var user = MDC.putCloseable("userId", principal)) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null,
                    List.of(new SimpleGrantedAuthority("SCOPE_tianxuan:agent:" + permission))));
            action.run();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static AgentObservationEventVO event(String runId, String suffix, long sequence, String phase,
            String status, Map<String, Object> content) {
        return new AgentObservationEventVO(1, runId + "-" + suffix, "2", "101", "11", "12", "session", "turn",
                runId, null, runId, "trace", sequence, Instant.parse("2026-12-20T00:00:00Z").plusSeconds(sequence),
                "agent", 1L, "CHAT", "RUN", phase, "agent", status, null, null, null,
                "END".equals(phase) ? 100L : null, null, null, null, null, null, content);
    }

    private static TianquanMeDataScopeVO user(long tenant, boolean content) {
        return new TianquanMeDataScopeVO(tenant, "tenant", false, false, 101L, null, "local", "local", 11L, 12L,
                List.of(), List.of(), List.of(), Set.of(), Set.of("tianxuan"), Set.of(MENU),
                content ? Set.of(CONTENT) : Set.of(), Map.of(MENU, TianquanCompiledScopeVO.selfScope()),
                content ? Map.of(CONTENT, TianquanCompiledScopeVO.selfScope()) : Map.of());
    }

    private static String[] properties(int port) {
        var props = new ArrayList<>(List.of("spring.profiles.active=test,k8s",
                "spring.jackson2.time-zone=UTC", "spring.jackson2.serialization.write-dates-as-timestamps=false",
                "egon.cola.platform.tianquan.shoubing.enabled=false", "egon.cola.platform.tianquan.jianshen.enabled=false",
                "tianxuan.security.tianquan-session.enabled=true",
                "tianxuan.security.tianquan-session.base-url=http://127.0.0.1:1",
                "tianquan.auth.issuer=https://tianquan.test.invalid", "tianquan.auth.redis.enabled=false",
                "egon.cola.component.id.enabled=true", "egon.cola.component.id.machine-id=1",
                "egon.cola.component.id.redis.enabled=false", "egon.cola.component.cache.enabled=false",
                MP + "enabled=true", MP + "ddl.enabled=false", MP + "data-scope.enabled=true",
                MP + "data-scope.require-context=false", MP + "data-scope.ignored-tables[0]=tianxuan_agent_observation_events",
                MP + "local-write-guard.enabled=true", MP + "sharding.enabled=true", MP + "sharding.mode=SHARDING",
                MP + "sharding.config-style=STRATEGY", MP + "sharding.transaction-default-type=LOCAL",
                MP + "sharding.tables.tianxuan_agent_observation_events.type=SINGLE",
                MP + "sharding.tables.tianxuan_agent_observation_events.data-source=master_data",
                MP + "sharding.tables.tianxuan_dtp_audit_events.type=STANDARD_TENANT_ID",
                MP + "sharding.tables.tianxuan_dtp_audit_events.shard-groups[0]=shard_0",
                MP + "sharding.tables.tianxuan_dtp_audit_events.shard-groups[1]=shard_1",
                MP + "sharding.tables.tianxuan_dtp_audit_events.tables-per-group=4",
                "mybatis-plus.mapper-locations=classpath*:mybatis/mapper/**/*.xml",
                "mybatis-plus.configuration.map-underscore-to-camel-case=true"));
        for (int i = 0; i < DATA_SOURCES.length; i++) {
            String prefix = MP + "sharding.data-sources[" + i + "].";
            props.add(prefix + "name=" + DATA_SOURCES[i]);
            props.add(prefix + "logical-name=" + DATA_SOURCES[i]);
            props.add(prefix + "role=PRIMARY");
            props.add(prefix + "driver-class-name=org.postgresql.Driver");
            props.add(prefix + "jdbc-url=jdbc:postgresql://127.0.0.1:" + port + "/" + DATABASES[i]);
            props.add(prefix + "username=" + System.getProperty("user.name"));
            props.add(prefix + "password=");
        }
        return props.toArray(String[]::new);
    }

    private static PGSimpleDataSource physical(int port, String database) {
        var source = new PGSimpleDataSource();
        source.setURL("jdbc:postgresql://127.0.0.1:" + port + "/" + database);
        source.setUser(System.getProperty("user.name"));
        return source;
    }

    private static void migrate(int port, String database, String migration) throws Exception {
        String sql = new ClassPathResource("db/egon-mp/" + migration).getContentAsString(StandardCharsets.UTF_8);
        try (var conn = physical(port, database).getConnection(); var statement = conn.createStatement()) {
            statement.execute(sql);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ComponentScan(basePackageClasses = {AgentObservationController.class, AgentObservationManage.class,
            AgentObservationDomainServiceImpl.class, TianxuanAgentObservationEventsRepository.class,
            AgentObservationEventConverter.class})
    static class ProbeConfig {
        @Bean
        TianquanJwtVerifier.JwksKeySource offlineJwks() {
            return Map::of;
        }

        @Bean
        TianquanDataScopeProvider offlineDataScopeProvider() {
            return (token, application) -> Optional.empty();
        }
    }
}
