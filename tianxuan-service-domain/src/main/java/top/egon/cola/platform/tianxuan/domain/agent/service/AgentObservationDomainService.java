package top.egon.cola.platform.tianxuan.domain.agent.service;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationDetailVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationSummaryVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentRunFeedbackCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPostureVO;
public interface AgentObservationDomainService {
    void ingest(long tenantId, AgentObservationEventVO event);
    PageResultRecord<AgentObservationRunVO> listRuns(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query);
    AgentObservationSummaryVO summarize(long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query);
    AgentObservationDetailVO detail(
            long tenantId, AgentObservationScopeVO scope, AgentObservationScopeVO contentScope, String runId);
    void submitFeedback(long tenantId, long actorUserId, AgentObservationScopeVO scope,
            String runId, AgentRunFeedbackCmd cmd);
    AgentSecurityPostureVO posture(
            long tenantId, AgentObservationScopeVO scope, int windowHours, String agentKey);
}
