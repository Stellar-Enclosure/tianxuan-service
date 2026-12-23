package top.egon.cola.platform.tianxuan.application.agent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.platform.tianxuan.application.agent.executor.command.AgentObservationIngestCmdExe;
import top.egon.cola.platform.tianxuan.application.agent.executor.query.AgentObservationQueryExe;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationDetailVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationSummaryVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentRunFeedbackCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPostureVO;

@Slf4j
@Service("agentObservationManage")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentObservationManage {
    private final AgentObservationIngestCmdExe ingestCmdExe;
    private final AgentObservationQueryExe queryExe;

    public void ingest(long tenantId, AgentObservationEventVO event) {
        ingestCmdExe.execute(tenantId, event);
    }

    public PageResultRecord<AgentObservationRunVO> listRuns(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        return queryExe.listRuns(tenantId, scope, query);
    }

    public AgentObservationSummaryVO summarize(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        return queryExe.summarize(tenantId, scope, query);
    }

    public AgentObservationDetailVO detail(
            long tenantId, AgentObservationScopeVO scope, AgentObservationScopeVO contentScope, String runId) {
        return queryExe.detail(tenantId, scope, contentScope, runId);
    }

    public void submitFeedback(long tenantId, long actorUserId, AgentObservationScopeVO scope,
            String runId, AgentRunFeedbackCmd cmd) {
        ingestCmdExe.submitFeedback(tenantId, actorUserId, scope, runId, cmd);
    }

    public AgentSecurityPostureVO posture(
            long tenantId, AgentObservationScopeVO scope, int windowHours, String agentKey) {
        return queryExe.posture(tenantId, scope, windowHours, agentKey);
    }
}
