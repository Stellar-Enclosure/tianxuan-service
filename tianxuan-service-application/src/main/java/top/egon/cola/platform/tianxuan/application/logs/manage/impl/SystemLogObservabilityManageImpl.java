package top.egon.cola.platform.tianxuan.application.logs.manage.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import top.egon.cola.platform.tianxuan.application.logs.manage.SystemLogObservabilityManage;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogContextQuery;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogFacetSnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogQueryReport;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogSearchCriteria;
import top.egon.cola.platform.tianxuan.domain.logs.service.SystemLogDomainService;

@Service("systemLogObservabilityManage")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class SystemLogObservabilityManageImpl implements SystemLogObservabilityManage {

    @Qualifier("systemLogDomainService")
    private final SystemLogDomainService domainService;

    @Override
    public SystemLogFacetSnapshot getFacets(String namespace, String pod) {
        return domainService.getFacets(namespace, pod);
    }

    @Override
    public SystemLogQueryReport queryLogs(SystemLogSearchCriteria criteria) {
        return domainService.queryLogs(criteria);
    }

    @Override
    public SystemLogQueryReport queryContext(SystemLogContextQuery contextQuery) {
        return domainService.queryContext(contextQuery);
    }
}
