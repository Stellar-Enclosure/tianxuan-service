package top.egon.cola.platform.tianxuan.application.agent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.platform.tianxuan.application.agent.executor.command.AgentEvaluationCmdExe;
import top.egon.cola.platform.tianxuan.application.agent.executor.query.AgentEvaluationQueryExe;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseFromRunCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseUpsertCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunComparisonVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunExecuteRedTeamCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunImportCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;

@Slf4j
@Service("agentEvaluationManage")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentEvaluationManage {
    private final AgentEvaluationCmdExe cmdExe;
    private final AgentEvaluationQueryExe queryExe;

    public PageResultRecord<AgentEvalCaseVO> listCases(long tenantId, AgentEvalCaseQuery query) {
        return queryExe.listCases(tenantId, query);
    }

    public AgentEvalCaseVO createCase(long tenantId, long actorUserId, AgentEvalCaseUpsertCmd cmd) {
        return cmdExe.createCase(tenantId, actorUserId, cmd);
    }

    public AgentEvalCaseVO updateCase(long tenantId, long actorUserId, long caseId, AgentEvalCaseUpsertCmd cmd) {
        return cmdExe.updateCase(tenantId, actorUserId, caseId, cmd);
    }

    public void deleteCase(long tenantId, long actorUserId, long caseId) {
        cmdExe.deleteCase(tenantId, actorUserId, caseId);
    }

    public AgentEvalCaseVO promoteFromRun(long tenantId, long actorUserId, AgentObservationScopeVO scope,
            AgentObservationScopeVO contentScope, String runId, AgentEvalCaseFromRunCmd cmd) {
        return cmdExe.promoteFromRun(tenantId, actorUserId, scope, contentScope, runId, cmd);
    }

    public int seedRedTeamCases(long tenantId, long actorUserId, String agentKey) {
        return cmdExe.seedRedTeamCases(tenantId, actorUserId, agentKey);
    }

    public PageResultRecord<AgentEvalRunVO> listRuns(long tenantId, AgentEvalRunQuery query) {
        return queryExe.listRuns(tenantId, query);
    }

    public AgentEvalRunVO getRun(long tenantId, long evalRunId) {
        return queryExe.getRun(tenantId, evalRunId);
    }

    public AgentEvalRunVO executeRedTeam(long tenantId, long actorUserId, AgentEvalRunExecuteRedTeamCmd cmd) {
        return cmdExe.executeRedTeam(tenantId, actorUserId, cmd);
    }

    public AgentEvalRunVO importRun(long tenantId, long actorUserId, AgentEvalRunImportCmd cmd) {
        return cmdExe.importRun(tenantId, actorUserId, cmd);
    }

    public AgentEvalRunComparisonVO compareRuns(long tenantId, long baselineRunId, long candidateRunId) {
        return queryExe.compareRuns(tenantId, baselineRunId, candidateRunId);
    }
}
