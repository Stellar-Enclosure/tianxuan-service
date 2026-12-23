package top.egon.cola.platform.tianxuan.infrastructure.agent.repo;

import java.time.Instant;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Repository;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.component.common.mybatis.extension.EgonColaRepository;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationSummaryVO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.dao.TianxuanAgentObservationEventsDAO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.AgentObservationPostureRow;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.AgentObservationTotalsVO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentObservationEventsPO;

@Slf4j
@Validated
@Repository("tianxuanAgentObservationEventsRepository")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class TianxuanAgentObservationEventsRepository
        extends EgonColaRepository<TianxuanAgentObservationEventsDAO, TianxuanAgentObservationEventsPO> {
    @Getter
    @Qualifier("tianxuanAgentObservationEventsDAO")
    private final TianxuanAgentObservationEventsDAO baseMapper;

    @Getter(AccessLevel.PROTECTED)
    @Qualifier(
            "egon.cola.component.mybatis-plus-top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties")
    private final EgonColaMybatisPlusProperties properties;

    public String findEventDigest(long tenantId, String eventId) {
        return baseMapper.findEventDigest(tenantId, eventId);
    }

    public long countRuns(long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        return baseMapper.countRuns(tenantId, scope, query);
    }

    public List<AgentObservationRunVO> selectRuns(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query, int limit, long offset) {
        return baseMapper.selectRuns(tenantId, scope, query, limit, offset);
    }

    public AgentObservationTotalsVO summarizeRuns(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        return baseMapper.summarizeRuns(tenantId, scope, query);
    }

    public List<AgentObservationSummaryVO.Breakdown> summarizeModels(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        return baseMapper.summarizeModels(tenantId, scope, query);
    }

    public List<AgentObservationSummaryVO.Breakdown> summarizeTools(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        return baseMapper.summarizeTools(tenantId, scope, query);
    }

    public List<AgentObservationSummaryVO.Breakdown> summarizeGuards(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        return baseMapper.summarizeGuards(tenantId, scope, query);
    }

    public List<TianxuanAgentObservationEventsPO> selectRootEvents(long tenantId, AgentObservationScopeVO scope,
            AgentObservationScopeVO contentScope, String rootRunId, int limit) {
        return baseMapper.selectRootEvents(tenantId, scope, contentScope, rootRunId, limit);
    }

    public List<AgentObservationPostureRow> selectPostureEvents(
            long tenantId, AgentObservationScopeVO scope, Instant from, String agentKey, int limit) {
        return baseMapper.selectPostureEvents(tenantId, scope, from, agentKey, limit);
    }
}
