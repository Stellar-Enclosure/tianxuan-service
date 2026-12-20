package top.egon.cola.platform.tianxuan.starter.config;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import top.egon.cola.component.yuheng.openapi.webmvc.YuhengHttpPayloadAuditAutoConfiguration;
import top.egon.cola.component.yuheng.openapi.webmvc.YuhengHttpPayloadAuditFilter;

class AgentObservationHttpAuditTest {
    private static final String OBSERVATIONS = "/api/v1/tianxuan/agent-observations";
    private static final String INPUT = "{\"content\":\"synthetic-input\"}";
    private static final String OUTPUT = "{\"content\":\"synthetic-output\"}";
    private static final String TRACE = "12345678901234567890123456789012";
    private final ObjectMapper mapper = new ObjectMapper();
    private Logger logger;
    private Level originalLevel;
    private boolean originalAdditive;
    private ListAppender<ILoggingEvent> records;

    @BeforeEach
    void capture() {
        logger = (Logger) LoggerFactory.getLogger(YuhengHttpPayloadAuditFilter.AUDIT_LOGGER_NAME);
        originalLevel = logger.getLevel();
        originalAdditive = logger.isAdditive();
        logger.setLevel(Level.INFO);
        logger.setAdditive(false);
        records = new ListAppender<>();
        records.start();
        logger.addAppender(records);
    }

    @AfterEach
    void release() {
        logger.detachAppender(records);
        records.stop();
        logger.setLevel(originalLevel);
        logger.setAdditive(originalAdditive);
        MDC.clear();
    }

    @Test
    void observationEndpointsKeepMetadataWithoutRecordingEitherBody() {
        runner().run(context -> {
            assertThat(context).hasNotFailed();
            var filter = context.getBean(YuhengHttpPayloadAuditFilter.class);
            for (String path : List.of(OBSERVATIONS, OBSERVATIONS + "/events", OBSERVATIONS + "/runs",
                         OBSERVATIONS + "/summary", OBSERVATIONS + "/runs/run-1", OBSERVATIONS + "/runs/run.js",
                         "/api/v1/tianxuan/agent%2Dobservations/runs/run-1",
                         "/api/v1/tianxuan/agent-observations;v=1/runs;v=1/run-1",
                         "/api/v1/tianxuan//agent-observations//runs")) {
                records.list.clear();
                var request = request("POST", "/context" + path);
                request.setContextPath("/context");
                var response = new MockHttpServletResponse();
                try (var trace = MDC.putCloseable("traceId", TRACE);
                        var actor = MDC.putCloseable("userId", "service:tianji-agent-m2m");
                        var tenant = MDC.putCloseable("tenantId", "2")) {
                    filter.doFilter(request, response, (req, res) -> {
                        assertThat(req).isSameAs(request);
                        assertThat(res).isSameAs(response);
                        assertThat(req.getInputStream().readAllBytes()).isEqualTo(INPUT.getBytes(StandardCharsets.UTF_8));
                        ((HttpServletResponse) res).setStatus(201);
                        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        res.getWriter().write(OUTPUT);
                    });
                }
                assertThat(response.getStatus()).isEqualTo(201);
                assertThat(response.getContentAsString()).isEqualTo(OUTPUT);
                JsonNode event = event();
                assertThat(event.path("path").asText()).isEqualTo("/context" + path);
                assertThat(event.path("httpStatus").asInt()).isEqualTo(201);
                assertThat(event.path("durationMs").asLong()).isNotNegative();
                assertThat(event.path("actorId").asText()).isEqualTo("service:tianji-agent-m2m");
                assertThat(event.path("traceId").asText()).isEqualTo(TRACE);
                assertThat(event.path("request").path("tenantId").asText()).isEqualTo("2");
                assertThat(event.path("request").path("headers").path("authorization").asText()).isEqualTo("Bearer ***");
                assertThat(event.path("request").path("body").isNull()).as(path).isTrue();
                assertThat(event.path("response").path("body").isNull()).as(path).isTrue();
            }
        });
    }

    @Test
    void observationDetailReturnsOriginalGetResponseWithoutCapturingIt() {
        runner().run(context -> {
            var request = new MockHttpServletRequest("GET", OBSERVATIONS + "/runs/run-1");
            request.setQueryString("includeContent=true");
            var response = new MockHttpServletResponse();
            context.getBean(YuhengHttpPayloadAuditFilter.class).doFilter(request, response, (req, res) -> {
                assertThat(req).isSameAs(request);
                assertThat(res).isSameAs(response);
                res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                res.getWriter().write(OUTPUT);
            });
            assertThat(response.getContentAsString()).isEqualTo(OUTPUT);
            JsonNode event = event();
            assertThat(event.path("method").asText()).isEqualTo("GET");
            assertThat(event.path("httpStatus").asInt()).isEqualTo(200);
            assertThat(event.path("request").path("queryString").asText()).isEqualTo("includeContent=true");
            assertThat(event.path("response").path("body").isNull()).isTrue();
        });
    }

    @Test
    void authenticationRejectionDoesNotDrainUnreadObservationBody() {
        runner().run(context -> {
            var reads = new AtomicInteger();
            var request = new MockHttpServletRequest("POST", OBSERVATIONS + "/events") {
                @Override
                public ServletInputStream getInputStream() {
                    reads.incrementAndGet();
                    return super.getInputStream();
                }
            };
            request.setContentType(MediaType.APPLICATION_JSON_VALUE);
            request.setContent(INPUT.getBytes(StandardCharsets.UTF_8));
            var response = new MockHttpServletResponse();
            context.getBean(YuhengHttpPayloadAuditFilter.class).doFilter(request, response, (req, res) -> {
                assertThat(req).isSameAs(request);
                assertThat(res).isSameAs(response);
                ((HttpServletResponse) res).setStatus(401);
                res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                res.getOutputStream().write(OUTPUT.getBytes(StandardCharsets.UTF_8));
            });
            assertThat(reads).hasValue(0);
            assertThat(response.getContentAsString()).isEqualTo(OUTPUT);
            JsonNode event = event();
            assertThat(event.path("httpStatus").asInt()).isEqualTo(401);
            assertThat(event.path("successful").asBoolean()).isFalse();
            assertThat(event.path("request").path("body").isNull()).isTrue();
            assertThat(event.path("response").path("body").isNull()).isTrue();
        });
    }

    @Test
    void ordinaryHttpPayloadAuditAndOneRegistrationArePreserved() {
        runner().withPropertyValues("egon.cola.component.yuheng.openapi.application-code=tianxuan-service",
                         "egon.cola.component.yuheng.audit-log.order=-1000")
                .run(context -> {
                    assertThat(context).hasSingleBean(YuhengHttpPayloadAuditFilter.class);
                    assertThat(context).hasSingleBean(FilterRegistrationBean.class);
                    var filter = context.getBean(YuhengHttpPayloadAuditFilter.class);
                    var registration = context.getBean("yuhengHttpPayloadAuditFilterRegistration", FilterRegistrationBean.class);
                    assertThat(registration.getFilter()).isSameAs(filter);
                    assertThat(registration.getOrder()).isEqualTo(-1000);
                    assertThat(registration.getFilterName()).isEqualTo("yuhengHttpPayloadAuditFilter");
                    var request = request("POST", OBSERVATIONS + "-other/events");
                    var response = new MockHttpServletResponse();
                    filter.doFilter(request, response, (req, res) -> {
                        req.getInputStream().readAllBytes();
                        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        res.getOutputStream().write(OUTPUT.getBytes(StandardCharsets.UTF_8));
                    });
                    JsonNode event = event();
                    assertThat(event.path("service").asText()).isEqualTo("tianxuan-service");
                    assertThat(event.path("request").path("body").path("content").asText()).isEqualTo("synthetic-input");
                    assertThat(event.path("response").path("body").path("content").asText()).isEqualTo("synthetic-output");
                });
    }

    @Test
    void disablingAuditRemovesBothTheFilterAndItsRegistration() {
        runner().withPropertyValues("egon.cola.component.yuheng.audit-log.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(YuhengHttpPayloadAuditFilter.class);
            assertThat(context).doesNotHaveBean("yuhengHttpPayloadAuditFilterRegistration");
        });
    }

    private WebApplicationContextRunner runner() {
        return new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(YuhengHttpPayloadAuditAutoConfiguration.class))
                .withUserConfiguration(FilterScan.class);
    }

    private static MockHttpServletRequest request(String method, String path) {
        var request = new MockHttpServletRequest(method, path);
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer synthetic-credential");
        request.setContent(INPUT.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private JsonNode event() throws Exception {
        assertThat(records.list).hasSize(1);
        String line = records.list.getFirst().getFormattedMessage();
        assertThat(line).startsWith(YuhengHttpPayloadAuditFilter.HTTP_AUDIT_MARKER_PREFIX);
        return mapper.readTree(line.substring(YuhengHttpPayloadAuditFilter.HTTP_AUDIT_MARKER_PREFIX.length()));
    }

    @Configuration(proxyBeanMethods = false)
    @ComponentScan(basePackageClasses = AgentObservationHttpAuditTest.class, useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                    pattern = ".*\\.TianxuanHttpPayloadAuditFilter"))
    static class FilterScan {}
}
