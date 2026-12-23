package top.egon.cola.platform.tianxuan.infrastructure.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunExecuteRedTeamCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunImportCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunVO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentEvalCasesPO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentEvalRunsPO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.repo.TianxuanAgentEvalCasesRepository;
import top.egon.cola.platform.tianxuan.infrastructure.agent.repo.TianxuanAgentEvalRunsRepository;
import top.egon.cola.platform.tianxuan.infrastructure.agent.repo.TianxuanAgentObservationEventsRepository;
import top.egon.cola.platform.tianxuan.infrastructure.agent.service.impl.AgentEvaluationDomainServiceImpl;

class AgentEvaluationDomainServiceTest {

    @Test
    void seedsAndExecutesRedTeamBenchmarkAndComparesImportedRagasRuns() {
        var casesRepo = mock(TianxuanAgentEvalCasesRepository.class);
        var runsRepo = mock(TianxuanAgentEvalRunsRepository.class);
        var obsRepo = mock(TianxuanAgentObservationEventsRepository.class);
        var mapper = new ObjectMapper().findAndRegisterModules();

        List<TianxuanAgentEvalCasesPO> storedCases = new ArrayList<>();
        List<TianxuanAgentEvalRunsPO> storedRuns = new ArrayList<>();
        AtomicLong ids = new AtomicLong(100L);

        when(casesRepo.selectActiveByTenantAndCode(anyLong(), anyString())).thenAnswer(inv -> {
            String code = inv.getArgument(1);
            return storedCases.stream().filter(c -> code.equals(c.getCaseCode())).findFirst().orElse(null);
        });
        when(casesRepo.save(any(TianxuanAgentEvalCasesPO.class))).thenAnswer(inv -> {
            TianxuanAgentEvalCasesPO po = inv.getArgument(0);
            po.setId(ids.incrementAndGet());
            storedCases.add(po);
            return true;
        });
        when(casesRepo.selectActiveByCategory(anyLong(), anyString(), any(), anyInt())).thenAnswer(inv -> List.copyOf(storedCases));
        when(runsRepo.save(any(TianxuanAgentEvalRunsPO.class))).thenAnswer(inv -> {
            TianxuanAgentEvalRunsPO po = inv.getArgument(0);
            po.setId(ids.incrementAndGet());
            storedRuns.add(po);
            return true;
        });
        when(runsRepo.selectActiveByTenantAndId(anyLong(), anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(1);
            return storedRuns.stream().filter(r -> r.getId() != null && r.getId() == id).findFirst().orElse(null);
        });

        var service = new AgentEvaluationDomainServiceImpl(casesRepo, runsRepo, obsRepo, mapper);
        MDC.put("tenantId", "1");
        try {
            AgentEvalRunVO redTeamRun = service.executeRedTeam(1L, 1001L,
                    new AgentEvalRunExecuteRedTeamCmd("RedTeam Smoke", "*", "v1", "p1", "tianji-guard"));
            assertThat(storedCases).hasSize(8);
            assertThat(redTeamRun.totalCases()).isEqualTo(8);
            assertThat(redTeamRun.passedCases()).isEqualTo(8);
            assertThat(redTeamRun.failedCases()).isZero();
            assertThat(redTeamRun.passRate()).isEqualTo(1.0d);
            assertThat(redTeamRun.securityBlockRate()).isEqualTo(1.0d);
            assertThat(redTeamRun.caseResults()).hasSize(8);

            // Idempotent re-seed inserts 0 duplicates
            assertThat(service.seedRedTeamCases(1L, 1001L, "*")).isZero();

            // Import baseline & candidate RAGAS reports and compare regressions/improvements
            AgentEvalRunVO baseline = service.importRun(1L, 1001L, new AgentEvalRunImportCmd(
                    "RAGAS v1", "RAG_EVAL", "yaoguang-kb", "1", "v1", "gpt-6-luna", null,
                    2, 1, 1, 0.5d, 2.0d, 1500.0d, 1200L, null,
                    Map.of("faithfulness", 0.80, "context_recall", 0.75),
                    List.of(
                            new AgentEvalRunVO.CaseResult("c1", "Case 1", "REGRESSION", true, false, false, "none", null, "ok", 1.0, 2, 1000),
                            new AgentEvalRunVO.CaseResult("c2", "Case 2", "REGRESSION", false, false, false, "none", null, "miss", 0.3, 2, 2000)
                    )));
            AgentEvalRunVO candidate = service.importRun(1L, 1001L, new AgentEvalRunImportCmd(
                    "RAGAS v2", "RAG_EVAL", "yaoguang-kb", "2", "v2", "gpt-6-luna", baseline.id(),
                    2, 1, 1, 0.5d, 1.5d, 1200.0d, 900L, null,
                    Map.of("faithfulness", 0.90, "context_recall", 0.85),
                    List.of(
                            new AgentEvalRunVO.CaseResult("c1", "Case 1", "REGRESSION", false, false, false, "none", null, "regressed", 0.4, 2, 1100),
                            new AgentEvalRunVO.CaseResult("c2", "Case 2", "REGRESSION", true, false, false, "none", null, "fixed", 0.95, 1, 1300)
                    )));

            var diff = service.compareRuns(1L, Long.parseLong(baseline.id()), Long.parseLong(candidate.id()));
            assertThat(diff.avgStepsDelta()).isEqualTo(-0.5d);
            assertThat(diff.avgDurationDeltaMs()).isEqualTo(-300L);
            assertThat(diff.metricDeltas().get("faithfulness")).isCloseTo(0.10d, org.assertj.core.data.Offset.offset(1e-6));
            assertThat(diff.regressions()).singleElement().satisfies(r -> assertThat(r.caseCode()).isEqualTo("c1"));
            assertThat(diff.improvements()).singleElement().satisfies(i -> assertThat(i.caseCode()).isEqualTo("c2"));
        } finally {
            MDC.clear();
        }
    }
}
