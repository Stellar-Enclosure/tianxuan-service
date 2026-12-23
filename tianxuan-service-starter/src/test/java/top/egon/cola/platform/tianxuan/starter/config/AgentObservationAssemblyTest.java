package top.egon.cola.platform.tianxuan.starter.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.shardingsphere.driver.api.ShardingSphereDataSourceFactory;
import org.apache.shardingsphere.single.config.SingleRuleConfiguration;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScannerRegistrar;
import org.postgresql.ds.PGSimpleDataSource;
import org.slf4j.MDC;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import top.egon.cola.component.common.core.validation.ValidationUtils;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthAutoConfiguration;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianxuan.adapter.agent.controller.AgentObservationController;
import top.egon.cola.platform.tianxuan.adapter.config.NativeRpcConfiguration;
import top.egon.cola.platform.tianxuan.adapter.filter.OrganizationAuthContextFilter;
import top.egon.cola.platform.tianxuan.application.agent.AgentObservationManage;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentObservationDomainService;
import top.egon.cola.platform.tianxuan.infrastructure.agent.converter.AgentObservationEventConverter;
import top.egon.cola.platform.tianxuan.infrastructure.agent.dao.TianxuanAgentObservationEventsDAO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.repo.TianxuanAgentObservationEventsRepository;
import top.egon.cola.platform.tianxuan.infrastructure.agent.service.impl.AgentObservationDomainServiceImpl;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.dao.DtpAuditEventDAO;
import top.egon.cola.platform.tianxuan.starter.OrganizationApplication;

/** Use the production application's actual MapperScan registrar, not an independently declared mapper package. */
class AgentObservationAssemblyTest {
    @Test
    void productionMapperScanWiresObservationBeansAndExistingDtpDaoInServletContext() {
        new WebApplicationContextRunner()
                .withInitializer(context
                        -> new MapperScannerRegistrar().registerBeanDefinitions(
                                AnnotationMetadata.introspect(OrganizationApplication.class),
                                (BeanDefinitionRegistry) context))
                .withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class, Jackson2AutoConfiguration.class,
                        SecurityAutoConfiguration.class, ServletWebSecurityAutoConfiguration.class,
                        ValidationAutoConfiguration.class, TianquanAuthAutoConfiguration.class))
                .withUserConfiguration(ObservationAssembly.class, OrganizationJacksonConfig.class,
                        InternalOpsSecurityConfiguration.class, OrganizationAuthContextFilter.class,
                        NativeRpcConfiguration.class)
                .withPropertyValues("spring.profiles.active=test,k8s", "spring.jackson2.time-zone=UTC",
                        "spring.jackson2.serialization.write-dates-as-timestamps=false",
                        "egon.cola.platform.tianquan.shoubing.enabled=false",
                        "egon.cola.platform.tianquan.jianshen.enabled=false",
                        "tianxuan.security.tianquan-session.enabled=true",
                        "tianxuan.security.tianquan-session.base-url=http://127.0.0.1:1",
                        "tianquan.auth.issuer=https://tianquan.test.invalid", "tianquan.auth.redis.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(TianxuanAgentObservationEventsDAO.class);
                    assertThat(context).hasSingleBean(DtpAuditEventDAO.class);
                    assertThat(context).hasSingleBean(TianxuanAgentObservationEventsRepository.class);
                    assertThat(context).hasSingleBean(AgentObservationDomainService.class);
                    assertThat(context).hasSingleBean(AgentObservationEventConverter.class);
                    assertThat(context).hasSingleBean(AgentObservationManage.class);
                    assertThat(context).hasSingleBean(AgentObservationController.class);
                    assertThat(context.getBean("jacksonObjectMapper")).isInstanceOf(ObjectMapper.class);
                    assertThat(context.getBean("internalOpsSecurityFilterChain"))
                            .isInstanceOf(SecurityFilterChain.class);
                    assertThat(context).hasSingleBean(TianquanJwtVerifier.class);
                    MockMvcBuilders.webAppContextSetup(context)
                            .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                            .build()
                            .perform(get("/api/v1/tianxuan/agent-observations/runs"))
                            .andExpect(status().isUnauthorized());
                    var mapper = context.getBean(TianxuanAgentObservationEventsDAO.class);
                    assertThat(mapper.countRuns(2, AgentObservationScopeVO.unrestricted(),
                                       AgentObservationQuery.builder().build()))
                            .isZero();
                    try (var ignored = MDC.putCloseable("tenantId", "2")) {
                        var page = context.getBean(AgentObservationManage.class)
                                           .listRuns(2, AgentObservationScopeVO.unrestricted(),
                                                   AgentObservationQuery.builder().build());
                        assertThat(page.records()).isEmpty();
                        assertThat(page.page().pageSize()).isEqualTo(50);
                    }
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(EgonColaMybatisPlusProperties.class)
    @ComponentScan(basePackageClasses = {AgentObservationController.class, AgentObservationManage.class,
                           AgentObservationDomainServiceImpl.class, AgentObservationEventConverter.class,
                           TianxuanAgentObservationEventsRepository.class})
    static class ObservationAssembly {
        @Bean
        DataSource dataSource() throws Exception {
            String localPostgresPort = System.getProperty("stellar.tianxuan.assembly.pg.port");
            if (localPostgresPort != null) {
                // Optional read-only probe against a dedicated disposable loopback DB prepared by this test operator.
                var postgres = new PGSimpleDataSource();
                postgres.setServerNames(new String[] {"127.0.0.1"});
                postgres.setPortNumbers(new int[] {Integer.parseInt(localPostgresPort)});
                postgres.setDatabaseName("stellar_observation_it");
                postgres.setUser(System.getProperty("user.name"));
                var singleRule = new SingleRuleConfiguration(
                        List.of("master_data.public.tianxuan_agent_observation_events",
                                "master_data.public.tianxuan_agent_eval_cases",
                                "master_data.public.tianxuan_agent_eval_runs"), "master_data");
                return ShardingSphereDataSourceFactory.createDataSource(
                        "agent_assembly_test", Map.of("master_data", postgres), List.of(singleRule), new Properties());
            }
            JdbcDataSource source = new JdbcDataSource();
            source.setURL(
                    "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;NON_KEYWORDS=SEQUENCE;DB_CLOSE_DELAY=-1");
            String migration = new ClassPathResource("db/egon-mp/V20261220_001__init_agent_observation_events.sql")
                                       .getContentAsString(StandardCharsets.UTF_8);
            int start = migration.indexOf("CREATE TABLE");
            String ddl = migration.substring(start, migration.indexOf(");", start) + 2)
                                 .replace("timestamptz(6)", "timestamp(6) with time zone");
            try (var connection = source.getConnection(); var statement = connection.createStatement()) {
                statement.execute(ddl);
                statement.execute("ALTER TABLE tianxuan_agent_observation_events ADD COLUMN ttft_ms bigint");
                statement.execute("ALTER TABLE tianxuan_agent_observation_events ADD COLUMN step_index integer");
            }
            return source;
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            var factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setMapperLocations(
                    new PathMatchingResourcePatternResolver().getResources("classpath*:mybatis/mapper/**/*.xml"));
            return factory.getObject();
        }

        // The isolated test supplies the same validation facade as MP AutoConfiguration; production has its own
        // factory.
        @Bean("egonColaValidationUtils")
        ValidationUtils validationUtils(Validator validator) {
            return new ValidationUtils(validator);
        }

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
