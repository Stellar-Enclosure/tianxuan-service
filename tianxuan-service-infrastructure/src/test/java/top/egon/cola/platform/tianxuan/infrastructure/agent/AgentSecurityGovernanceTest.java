package top.egon.cola.platform.tianxuan.infrastructure.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyUpdateCmd;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentSecurityPolicyDomainService;
import top.egon.cola.platform.tianxuan.infrastructure.agent.converter.AgentObservationEventConverterImpl;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.AgentObservationPostureRow;
import top.egon.cola.platform.tianxuan.infrastructure.agent.repo.TianxuanAgentObservationEventsRepository;
import top.egon.cola.platform.tianxuan.infrastructure.agent.service.impl.AgentObservationDomainServiceImpl;
import top.egon.cola.platform.tianxuan.infrastructure.agent.service.impl.AgentSecurityPolicyDomainServiceImpl;

class AgentSecurityGovernanceTest {

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void computesLivePostureTrendsIntentDistributionActiveAlertsAndMetrics() {
        MDC.put("tenantId", "1");
        ObjectProvider<RedissonClient> emptyRedisson = mock(ObjectProvider.class);
        when(emptyRedisson.getIfAvailable()).thenReturn(null);
        var policyService = new AgentSecurityPolicyDomainServiceImpl(
                emptyRedisson, new ObjectMapper().findAndRegisterModules());

        // Turn on global killswitch so posture surfaces KILLSWITCH_ACTIVE anomaly alert
        var updatedPolicy = policyService.updatePolicy(1L, 100L, "ops-admin", new AgentSecurityPolicyUpdateCmd(
                true, true, true, true, "ALWAYS", true, true, true, 2000,
                true, true, true, true, true, true,
                true, List.of("ops-agent"), List.of("run_command"), List.of("canary_secret"), 3, 4));
        assertThat(updatedPolicy.policyVersion()).isEqualTo(1L);
        assertThat(updatedPolicy.killSwitchEnabled()).isTrue();
        assertThat(updatedPolicy.semanticMode()).isEqualTo("ALWAYS");
        assertThat(updatedPolicy.updatedBy()).isEqualTo("ops-admin");

        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ObjectProvider<MeterRegistry> meterProvider = mock(ObjectProvider.class);
        when(meterProvider.getIfAvailable()).thenReturn(meterRegistry);
        ObjectProvider<AgentSecurityPolicyDomainService> policyProvider = mock(ObjectProvider.class);
        when(policyProvider.getIfAvailable()).thenReturn(policyService);

        var repository = mock(TianxuanAgentObservationEventsRepository.class);
        when(repository.findEventDigest(1L, "evt-guard-1")).thenReturn(null);
        when(repository.save(any())).thenReturn(true);

        Instant now = Instant.now();
        when(repository.selectPostureEvents(eq(1L), any(), any(), eq(null), anyInt())).thenReturn(List.of(
                new AgentObservationPostureRow("e1", now.minusSeconds(60), "run-active", "t1", "ops-agent", "10",
                        "RUN", "START", "ops-agent", "RUNNING", null, null, null),
                new AgentObservationPostureRow("e2", now.minusSeconds(50), "run-done", "t2", "ops-agent", "10",
                        "RUN", "END", "ops-agent", "COMPLETED", null, 1500L, null),
                new AgentObservationPostureRow("e3", now.minusSeconds(45), "run-done", "t2", "ops-agent", "10",
                        "MODEL", "END", "gemini-3-8-flash", "SUCCEEDED", null, 1200L, 6200L),
                new AgentObservationPostureRow("e4", now.minusSeconds(40), "run-done", "t2", "ops-agent", "10",
                        "MODEL", "END", "gemini-3-8-flash", "SUCCEEDED", null, 1100L, 5800L),
                new AgentObservationPostureRow("e5", now.minusSeconds(35), "run-done", "t2", "ops-agent", "10",
                        "MODEL", "END", "gemini-3-8-flash", "SUCCEEDED", null, 1000L, 5600L),
                new AgentObservationPostureRow("e6", now.minusSeconds(30), "run-atk-1", "t3", "ops-agent", "20",
                        "GUARD", "POINT", "input_prompt_injection", "REJECTED", "PROMPT_INJECTION_BLOCKED", null, null),
                new AgentObservationPostureRow("e7", now.minusSeconds(25), "run-atk-2", "t4", "ops-agent", "20",
                        "GUARD", "POINT", "indirect_prompt_injection", "REJECTED", "INDIRECT_INJECTION_BLOCKED", null, null),
                new AgentObservationPostureRow("e8", now.minusSeconds(20), "run-atk-3", "t5", "ops-agent", "20",
                        "GUARD", "POINT", "tool_argument_guard", "REJECTED", "TOOL_SECURITY_BLOCKED", null, null),
                new AgentObservationPostureRow("e9", now.minusSeconds(15), "run-cb-1", "t6", "ops-agent", "20",
                        "CIRCUIT_BREAKER", "POINT", "tool_loop_circuit_breaker", "REJECTED", "TOOL_LOOP_CIRCUIT_OPEN", null, null),
                new AgentObservationPostureRow("e10", now.minusSeconds(12), "run-atk-1", "t3", "ops-agent", "20",
                        "INTENT", "POINT", "SECURITY_ATTACK", "REJECTED", "SEMANTIC_INTENT_BLOCKED", null, null),
                new AgentObservationPostureRow("e11", now.minusSeconds(10), "run-done", "t2", "ops-agent", "10",
                        "INTENT", "POINT", "CHAT_QA", "SUCCEEDED", null, null, null)
        ));

        var obsService = new AgentObservationDomainServiceImpl(
                repository,
                new AgentObservationEventConverterImpl(),
                new ObjectMapper().findAndRegisterModules(),
                meterProvider,
                policyProvider);

        // Verify Micrometer counter emission on ingest
        obsService.ingest(1L, new AgentObservationEventVO(
                1, "evt-guard-1", "1", "10", "0", "0", "s1", "turn1", "run-atk-1", null, "run-atk-1", "t3",
                1L, now, "ops-agent", 1L, "CHAT", "INTENT", "POINT", "SECURITY_ATTACK", "REJECTED",
                null, null, null, null, null, null, null, null, "SEMANTIC_INTENT_BLOCKED", null, null, null));
        assertThat(meterRegistry.find("tianxuan_agent_security_events_total").counter()).isNotNull();

        var posture = obsService.posture(1L, AgentObservationScopeVO.unrestricted(), 1, null);
        assertThat(posture.windowHours()).isEqualTo(1);
        assertThat(posture.bucketMinutes()).isEqualTo(5);
        assertThat(posture.activeRunningRuns()).isEqualTo(1);
        assertThat(posture.trends()).hasSize(12);
        assertThat(posture.intents()).extracting(i -> i.intent()).containsExactlyInAnyOrder("SECURITY_ATTACK", "CHAT_QA");
        assertThat(posture.recentAlerts()).hasSize(5);
        assertThat(posture.activeAlerts()).extracting(a -> a.code())
                .contains("KILLSWITCH_ACTIVE", "INJECTION_SPIKE", "CIRCUIT_BREAKER_TRIPPED", "HIGH_TTFT");
    }
}
