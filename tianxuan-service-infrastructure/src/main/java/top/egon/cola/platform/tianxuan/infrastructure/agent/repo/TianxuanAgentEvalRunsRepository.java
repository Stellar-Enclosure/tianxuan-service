package top.egon.cola.platform.tianxuan.infrastructure.agent.repo;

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
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunQuery;
import top.egon.cola.platform.tianxuan.infrastructure.agent.dao.TianxuanAgentEvalRunsDAO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentEvalRunsPO;

@Slf4j
@Validated
@Repository("tianxuanAgentEvalRunsRepository")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class TianxuanAgentEvalRunsRepository
        extends EgonColaRepository<TianxuanAgentEvalRunsDAO, TianxuanAgentEvalRunsPO> {
    @Getter
    @Qualifier("tianxuanAgentEvalRunsDAO")
    private final TianxuanAgentEvalRunsDAO baseMapper;

    @Getter(AccessLevel.PROTECTED)
    @Qualifier(
            "egon.cola.component.mybatis-plus-top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties")
    private final EgonColaMybatisPlusProperties properties;

    public long countRuns(long tenantId, AgentEvalRunQuery query) {
        return baseMapper.countRuns(tenantId, query);
    }

    public List<TianxuanAgentEvalRunsPO> selectRuns(long tenantId, AgentEvalRunQuery query, int limit, long offset) {
        return baseMapper.selectRuns(tenantId, query, limit, offset);
    }

    public TianxuanAgentEvalRunsPO selectActiveByTenantAndId(long tenantId, long id) {
        return baseMapper.selectActiveByTenantAndId(tenantId, id);
    }
}
