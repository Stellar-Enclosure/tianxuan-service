package top.egon.cola.platform.tianxuan.application.agent.executor.query;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunComparisonVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentEvaluationDomainService;

@Slf4j
@Component
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentEvaluationQueryExe {
    private final AgentEvaluationDomainService domain;

    public PageResultRecord<AgentEvalCaseVO> listCases(long tenantId, AgentEvalCaseQuery query) {
        return domain.listCases(tenantId, query);
    }

    public PageResultRecord<AgentEvalRunVO> listRuns(long tenantId, AgentEvalRunQuery query) {
        return domain.listRuns(tenantId, query);
    }

    public AgentEvalRunVO getRun(long tenantId, long evalRunId) {
        return domain.getRun(tenantId, evalRunId);
    }

    public AgentEvalRunComparisonVO compareRuns(long tenantId, long baselineRunId, long candidateRunId) {
        return domain.compareRuns(tenantId, baselineRunId, candidateRunId);
    }
}
