package top.egon.cola.platform.tianxuan.domain.agent.service;
import top.egon.cola.platform.tianxuan.domain.agent.entities.*;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
public interface AgentObservationDomainService {
    void ingest(long tenantId, AgentObservationEventVO event);
    PageResultRecord<AgentObservationRunVO> listRuns(long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query);
    AgentObservationSummaryVO summarize(long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query);
    AgentObservationDetailVO detail(long tenantId, AgentObservationScopeVO scope, AgentObservationScopeVO contentScope, String runId);
}
