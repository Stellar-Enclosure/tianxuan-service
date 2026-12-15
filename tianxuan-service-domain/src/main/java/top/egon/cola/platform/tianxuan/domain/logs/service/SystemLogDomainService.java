package top.egon.cola.platform.tianxuan.domain.logs.service;

import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogContextQuery;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogFacetSnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogQueryReport;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogSearchCriteria;

/**
 * Domain contract for read-only unified system runtime log observation backed by Grafana Loki.
 */
public interface SystemLogDomainService {

    SystemLogFacetSnapshot getFacets(String namespace, String pod);

    SystemLogQueryReport queryLogs(SystemLogSearchCriteria criteria);

    SystemLogQueryReport queryContext(SystemLogContextQuery contextQuery);
}
