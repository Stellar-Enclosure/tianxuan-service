package top.egon.cola.platform.tianxuan.domain.agent.service;

import top.egon.cola.component.common.core.pojo.PageResultRecord;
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

public interface AgentEvaluationDomainService {
    PageResultRecord<AgentEvalCaseVO> listCases(long tenantId, AgentEvalCaseQuery query);

    AgentEvalCaseVO createCase(long tenantId, long actorUserId, AgentEvalCaseUpsertCmd cmd);

    AgentEvalCaseVO updateCase(long tenantId, long actorUserId, long caseId, AgentEvalCaseUpsertCmd cmd);

    void deleteCase(long tenantId, long actorUserId, long caseId);

    AgentEvalCaseVO promoteFromRun(long tenantId, long actorUserId, AgentObservationScopeVO scope,
            AgentObservationScopeVO contentScope, String runId, AgentEvalCaseFromRunCmd cmd);

    int seedRedTeamCases(long tenantId, long actorUserId, String agentKey);

    PageResultRecord<AgentEvalRunVO> listRuns(long tenantId, AgentEvalRunQuery query);

    AgentEvalRunVO getRun(long tenantId, long evalRunId);

    AgentEvalRunVO executeRedTeam(long tenantId, long actorUserId, AgentEvalRunExecuteRedTeamCmd cmd);

    AgentEvalRunVO importRun(long tenantId, long actorUserId, AgentEvalRunImportCmd cmd);

    AgentEvalRunComparisonVO compareRuns(long tenantId, long baselineRunId, long candidateRunId);
}
