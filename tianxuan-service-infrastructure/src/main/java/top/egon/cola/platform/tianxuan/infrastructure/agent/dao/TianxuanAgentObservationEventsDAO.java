package top.egon.cola.platform.tianxuan.infrastructure.agent.dao;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.mybatis.extension.EgonColaMapper;
import top.egon.cola.component.common.mybatis.model.EgonColaModelValidationGroups;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationSummaryVO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.AgentObservationPostureRow;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.AgentObservationTotalsVO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentObservationEventsPO;

@Mapper
@Validated
public interface TianxuanAgentObservationEventsDAO extends EgonColaMapper<TianxuanAgentObservationEventsPO> {
    String findEventDigest(@Param("tenantId") long tenantId, @Param("eventId") String eventId);
    long countRuns(@Param("tenantId") long tenantId, @Param("scope") AgentObservationScopeVO scope,
            @Param("query") AgentObservationQuery query);
    List<AgentObservationRunVO> selectRuns(@Param("tenantId") long tenantId,
            @Param("scope") AgentObservationScopeVO scope, @Param("query") AgentObservationQuery query,
            @Param("limit") int limit, @Param("offset") long offset);
    AgentObservationTotalsVO summarizeRuns(@Param("tenantId") long tenantId,
            @Param("scope") AgentObservationScopeVO scope, @Param("query") AgentObservationQuery query);
    List<AgentObservationSummaryVO.Breakdown> summarizeModels(@Param("tenantId") long tenantId,
            @Param("scope") AgentObservationScopeVO scope, @Param("query") AgentObservationQuery query);
    List<AgentObservationSummaryVO.Breakdown> summarizeTools(@Param("tenantId") long tenantId,
            @Param("scope") AgentObservationScopeVO scope, @Param("query") AgentObservationQuery query);
    List<AgentObservationSummaryVO.Breakdown> summarizeGuards(@Param("tenantId") long tenantId,
            @Param("scope") AgentObservationScopeVO scope, @Param("query") AgentObservationQuery query);
    List<TianxuanAgentObservationEventsPO> selectRootEvents(@Param("tenantId") long tenantId,
            @Param("scope") AgentObservationScopeVO scope, @Param("contentScope") AgentObservationScopeVO contentScope,
            @Param("rootRunId") String rootRunId, @Param("limit") int limit);
    List<AgentObservationPostureRow> selectPostureEvents(@Param("tenantId") long tenantId,
            @Param("scope") AgentObservationScopeVO scope, @Param("from") Instant from,
            @Param("agentKey") String agentKey, @Param("limit") int limit);
}
