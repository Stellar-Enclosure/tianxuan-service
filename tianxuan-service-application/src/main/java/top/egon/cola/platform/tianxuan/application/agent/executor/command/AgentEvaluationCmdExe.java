package top.egon.cola.platform.tianxuan.application.agent.executor.command;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseFromRunCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseUpsertCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunExecuteRedTeamCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunImportCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentEvaluationDomainService;

@Slf4j
@Component
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentEvaluationCmdExe {
    private final AgentEvaluationDomainService domain;

    @Transactional
    public AgentEvalCaseVO createCase(long tenantId, long actorUserId, AgentEvalCaseUpsertCmd cmd) {
        return domain.createCase(tenantId, actorUserId, cmd);
    }

    @Transactional
    public AgentEvalCaseVO updateCase(long tenantId, long actorUserId, long caseId, AgentEvalCaseUpsertCmd cmd) {
        return domain.updateCase(tenantId, actorUserId, caseId, cmd);
    }

    @Transactional
    public void deleteCase(long tenantId, long actorUserId, long caseId) {
        domain.deleteCase(tenantId, actorUserId, caseId);
    }

    @Transactional
    public AgentEvalCaseVO promoteFromRun(long tenantId, long actorUserId, AgentObservationScopeVO scope,
            AgentObservationScopeVO contentScope, String runId, AgentEvalCaseFromRunCmd cmd) {
        return domain.promoteFromRun(tenantId, actorUserId, scope, contentScope, runId, cmd);
    }

    @Transactional
    public int seedRedTeamCases(long tenantId, long actorUserId, String agentKey) {
        return domain.seedRedTeamCases(tenantId, actorUserId, agentKey);
    }

    @Transactional
    public AgentEvalRunVO executeRedTeam(long tenantId, long actorUserId, AgentEvalRunExecuteRedTeamCmd cmd) {
        return domain.executeRedTeam(tenantId, actorUserId, cmd);
    }

    @Transactional
    public AgentEvalRunVO importRun(long tenantId, long actorUserId, AgentEvalRunImportCmd cmd) {
        return domain.importRun(tenantId, actorUserId, cmd);
    }
}
