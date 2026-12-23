package top.egon.cola.platform.tianxuan.starter.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.swagger.v3.oas.models.Operation;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.models.GroupedOpenApi;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.MultipleOpenApiSupportConfiguration;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import top.egon.cola.component.yuheng.openapi.config.GatewayOpenApiAutoConfiguration;
import top.egon.cola.component.yuheng.openapi.reporting.GatewayOpenApiDocumentGenerator;
import top.egon.cola.component.yuheng.openapi.webmvc.GatewayOpenApiWebMvcAutoConfiguration;
import org.springframework.web.method.HandlerMethod;
import top.egon.cola.component.yuheng.openapi.annotation.EgonGatewayPolicy;
import top.egon.cola.component.yuheng.openapi.config.GatewayOpenApiProperties;
import top.egon.cola.component.yuheng.openapi.customizer.EgonOperationCustomizer;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionMessage;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianxuan.adapter.agent.controller.AgentObservationController;
import top.egon.cola.platform.tianxuan.application.agent.AgentObservationManage;

/** Exercises the actual gateway OperationCustomizer and checks matching localized permission metadata. */
class AgentObservationOpenApiContractTest {
    @Test
    void gatewayOperationIdsPoliciesAndPermissionLabelsAreComplete() {
        var properties = new GatewayOpenApiProperties();
        properties.setPublishedGroups(List.of("tianxuan"));
        var customizer = new EgonOperationCustomizer(properties);
        var controller = new AgentObservationController(mock(AgentObservationManage.class));
        var controllerType = AgentObservationController.class;
        Set<String> labels = Arrays.stream(controllerType.getAnnotationsByType(PermissionMessage.class))
                                     .map(message -> message.pageCode() + "/" + message.key())
                                     .collect(Collectors.toSet());
        var methods =
                Arrays.stream(controllerType.getDeclaredMethods())
                        .filter(method -> method.isAnnotationPresent(io.swagger.v3.oas.annotations.Operation.class))
                        .toList();
        assertThat(methods).hasSize(5);
        for (var method : methods) {
            String operationId = method.getAnnotation(io.swagger.v3.oas.annotations.Operation.class).operationId();
            assertThat(operationId).endsWith("V1");
            var operation = customizer.customize(
                    new Operation().operationId(operationId), new HandlerMethod(controller, method));
            assertThat(operation.getOperationId()).isEqualTo(operationId);
            assertThat(operation.getExtensions()).containsKey("x-egon");
            var policy = method.getAnnotation(EgonGatewayPolicy.class);
            var resource = method.getAnnotation(PermissionResource.class);
            assertThat(resource).isNotNull();
            assertThat(labels).contains(resource.labelPage() + "/" + resource.labelKey());
            if (method.getName().equals("ingest")) {
                assertThat(policy.exposure()).isEqualTo(EgonGatewayPolicy.Exposure.INTERNAL);
                assertThat(policy.idempotency()).isEqualTo(EgonGatewayPolicy.Idempotency.TRUE);
                assertThat(resource.allowedPrincipals()).containsExactly(PermissionManifest.PrincipalType.SERVICE);
            } else {
                assertThat(policy.exposure()).isEqualTo(EgonGatewayPolicy.Exposure.EXTERNAL);
                assertThat(resource.allowedPrincipals()).containsExactly(PermissionManifest.PrincipalType.USER);
            }
            @SuppressWarnings("unchecked")
            var gatewayPolicy = (Map<String, Object>) ((Map<?, ?>) operation.getExtensions().get("x-egon")).get("policy");
            assertThat(gatewayPolicy.get("idempotent")).isEqualTo(true);
        }
    }

    @Test
    void generatesActualOpenApiDocumentWithoutNetworkOrApplicationDatabase() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class,
                        JacksonAutoConfiguration.class, Jackson2AutoConfiguration.class,
                        SpringDocConfiguration.class, SpringDocConfigProperties.class, SpringDocWebMvcConfiguration.class,
                        GatewayOpenApiAutoConfiguration.class, GatewayOpenApiWebMvcAutoConfiguration.class,
                        MultipleOpenApiSupportConfiguration.class))
                .withUserConfiguration(ObservationDocs.class)
                .withPropertyValues(
                        "egon.cola.component.yuheng.openapi.enabled=true",
                        "egon.cola.component.yuheng.openapi.biz-code=xingyuan",
                        "egon.cola.component.yuheng.openapi.application-code=tianxuan-service",
                        "egon.cola.component.yuheng.openapi.artifact-version=0.0.1",
                        "egon.cola.component.yuheng.openapi.build-id=local-observation-test",
                        "egon.cola.component.yuheng.openapi.published-groups[0]=tianxuan",
                        "egon.cola.component.yuheng.openapi.reporting.enabled=false",
                        "springdoc.api-docs.version=OPENAPI_3_1")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var generator = context.getBean(GatewayOpenApiDocumentGenerator.class);
                    String document = generator.generate(List.of("tianxuan")).get("tianxuan");
                    assertThat(document).contains("tianxuanAgentObservationIngestV1", "tianxuanAgentObservationRunsV1",
                            "tianxuanAgentObservationSummaryV1", "tianxuanAgentObservationRunDetailV1",
                            "tianxuanAgentObservationFeedbackV1",
                            "\"pageSize\"", "\"includeContent\"", "\"p95DurationMs\"", "\"rootRunId\"",
                            "\"guardBlockedCalls\"", "\"circuitBreakerTrips\"")
                            .contains("\"exposure\":\"INTERNAL\"", "\"exposure\":\"EXTERNAL\"");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class ObservationDocs {
        @Bean("agentObservationController")
        AgentObservationController agentObservationController() {
            return new AgentObservationController(mock(AgentObservationManage.class));
        }

        @Bean("tianxuan")
        GroupedOpenApi tianxuan() {
            return GroupedOpenApi.builder().group("tianxuan")
                    .pathsToMatch("/api/v1/tianxuan/agent-observations/**").build();
        }
    }
}
