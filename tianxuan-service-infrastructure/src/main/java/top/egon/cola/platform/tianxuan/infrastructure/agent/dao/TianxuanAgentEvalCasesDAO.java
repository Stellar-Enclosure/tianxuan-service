package top.egon.cola.platform.tianxuan.infrastructure.agent.dao;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.mybatis.extension.EgonColaMapper;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseQuery;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentEvalCasesPO;

@Mapper
@Validated
public interface TianxuanAgentEvalCasesDAO extends EgonColaMapper<TianxuanAgentEvalCasesPO> {
    long countCases(@Param("tenantId") long tenantId, @Param("query") AgentEvalCaseQuery query);

    List<TianxuanAgentEvalCasesPO> selectCases(@Param("tenantId") long tenantId,
            @Param("query") AgentEvalCaseQuery query, @Param("limit") int limit, @Param("offset") long offset);

    TianxuanAgentEvalCasesPO selectActiveByTenantAndId(@Param("tenantId") long tenantId, @Param("id") long id);

    TianxuanAgentEvalCasesPO selectActiveByTenantAndCode(
            @Param("tenantId") long tenantId, @Param("caseCode") String caseCode);

    List<TianxuanAgentEvalCasesPO> selectActiveByCategory(@Param("tenantId") long tenantId,
            @Param("category") String category, @Param("agentKey") String agentKey, @Param("limit") int limit);
}
