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
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseQuery;
import top.egon.cola.platform.tianxuan.infrastructure.agent.dao.TianxuanAgentEvalCasesDAO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentEvalCasesPO;

@Slf4j
@Validated
@Repository("tianxuanAgentEvalCasesRepository")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class TianxuanAgentEvalCasesRepository
        extends EgonColaRepository<TianxuanAgentEvalCasesDAO, TianxuanAgentEvalCasesPO> {
    @Getter
    @Qualifier("tianxuanAgentEvalCasesDAO")
    private final TianxuanAgentEvalCasesDAO baseMapper;

    @Getter(AccessLevel.PROTECTED)
    @Qualifier(
            "egon.cola.component.mybatis-plus-top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties")
    private final EgonColaMybatisPlusProperties properties;

    public long countCases(long tenantId, AgentEvalCaseQuery query) {
        return baseMapper.countCases(tenantId, query);
    }

    public List<TianxuanAgentEvalCasesPO> selectCases(long tenantId, AgentEvalCaseQuery query, int limit, long offset) {
        return baseMapper.selectCases(tenantId, query, limit, offset);
    }

    public TianxuanAgentEvalCasesPO selectActiveByTenantAndId(long tenantId, long id) {
        return baseMapper.selectActiveByTenantAndId(tenantId, id);
    }

    public TianxuanAgentEvalCasesPO selectActiveByTenantAndCode(long tenantId, String caseCode) {
        return baseMapper.selectActiveByTenantAndCode(tenantId, caseCode);
    }

    public List<TianxuanAgentEvalCasesPO> selectActiveByCategory(
            long tenantId, String category, String agentKey, int limit) {
        return baseMapper.selectActiveByCategory(tenantId, category, agentKey, limit);
    }
}
