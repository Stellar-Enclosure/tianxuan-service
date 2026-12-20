package top.egon.cola.platform.tianxuan.application.agent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationDetailVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationSummaryVO;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentObservationDomainService;

@Slf4j
@Service("agentObservationManage")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentObservationManage {
    private final AgentObservationDomainService domain;
    public void ingest(long tenantId, AgentObservationEventVO event) {
        domain.ingest(tenantId, event);
    }

    public PageResultRecord<AgentObservationRunVO> listRuns(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        validate(query);
        return domain.listRuns(tenantId, scope, query);
    }

    public AgentObservationSummaryVO summarize(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        validate(query);
        return domain.summarize(tenantId, scope, query);
    }

    public AgentObservationDetailVO detail(
            long tenantId, AgentObservationScopeVO scope, AgentObservationScopeVO contentScope, String runId) {
        return domain.detail(tenantId, scope, contentScope, runId);
    }

    private static void validate(AgentObservationQuery query) {
        if (query.getFrom() != null && query.getTo() != null && !query.getFrom().isBefore(query.getTo())) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.VALIDATION, "AGENT_OBSERVATION_DATE_RANGE", "from must be before to");
        }
    }
}
