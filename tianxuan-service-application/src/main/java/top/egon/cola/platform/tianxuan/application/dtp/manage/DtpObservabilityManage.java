package top.egon.cola.platform.tianxuan.application.dtp.manage;

import top.egon.cola.platform.tianxuan.application.dtp.pojo.command.ResizeDtpExecutorCommand;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.command.UpdateDtpVirtualLimitCommand;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.query.DtpAuditQuery;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.query.DtpMetricsQuery;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpAuditRecord;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpExecutorSnapshot;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpMetricSeries;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpOverviewReport;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpPublishOutcome;
import top.egon.cola.platform.tianxuan.domain.dtp.service.DtpGovernanceDomainService;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface DtpObservabilityManage {

    DtpOverviewReport getOverviewReport();

    Set<String> listApps();

    Set<String> listInstances(String appName);

    List<DtpExecutorSnapshot> listExecutors(String appName, String instanceId);

    Optional<DtpExecutorSnapshot> getExecutor(String appName, String instanceId, String executorName);

    DtpPublishOutcome resizeExecutor(ResizeDtpExecutorCommand command);

    DtpPublishOutcome batchResizeExecutor(ResizeDtpExecutorCommand command);

    DtpPublishOutcome updateVirtualLimit(UpdateDtpVirtualLimitCommand command);

    List<DtpMetricSeries> queryMetrics(DtpMetricsQuery query);

    DtpGovernanceDomainService.AuditPage queryAuditRecords(DtpAuditQuery query);

    List<DtpAuditRecord> queryRedisAuditEvents(String appName, String utcDate);
}
