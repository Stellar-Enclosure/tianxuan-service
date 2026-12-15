package top.egon.cola.platform.tianxuan.application.logs.manage;

import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogContextQuery;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogFacetSnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogQueryReport;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogSearchCriteria;

/**
 * Application orchestration port for Tianxuan unified system runtime logs.
 */
public interface SystemLogObservabilityManage {

    SystemLogFacetSnapshot getFacets(String namespace, String pod);

    SystemLogQueryReport queryLogs(SystemLogSearchCriteria criteria);

    SystemLogQueryReport queryContext(SystemLogContextQuery contextQuery);
}
