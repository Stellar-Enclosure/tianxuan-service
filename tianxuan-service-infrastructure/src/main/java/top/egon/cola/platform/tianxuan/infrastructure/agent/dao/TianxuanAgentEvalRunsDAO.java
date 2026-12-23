package top.egon.cola.platform.tianxuan.infrastructure.agent.dao;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.validation.annotation.Validated;
import top.egon.cola.component.common.mybatis.extension.EgonColaMapper;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunQuery;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentEvalRunsPO;

@Mapper
@Validated
public interface TianxuanAgentEvalRunsDAO extends EgonColaMapper<TianxuanAgentEvalRunsPO> {
    long countRuns(@Param("tenantId") long tenantId, @Param("query") AgentEvalRunQuery query);

    List<TianxuanAgentEvalRunsPO> selectRuns(@Param("tenantId") long tenantId,
            @Param("query") AgentEvalRunQuery query, @Param("limit") int limit, @Param("offset") long offset);

    TianxuanAgentEvalRunsPO selectActiveByTenantAndId(@Param("tenantId") long tenantId, @Param("id") long id);
}
