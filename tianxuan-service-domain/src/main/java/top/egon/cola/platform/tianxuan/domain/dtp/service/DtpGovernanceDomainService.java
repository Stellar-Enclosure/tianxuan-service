package top.egon.cola.platform.tianxuan.domain.dtp.service;

import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpAuditRecord;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpExecutorSnapshot;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpMetricSeries;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpOverviewReport;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpPublishOutcome;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Domain service contract for DTP live control plane, Prometheus observability, and PostgreSQL audit persistence.
 */
public interface DtpGovernanceDomainService {

    DtpOverviewReport buildOverviewReport();

    Set<String> listApps();

    Set<String> listInstances(String appName);

    List<DtpExecutorSnapshot> listExecutors(String appName, String instanceId);

    Optional<DtpExecutorSnapshot> getExecutor(String appName, String instanceId, String executorName);

    DtpPublishOutcome publishResize(String appName,
                                    String instanceId,
                                    String executorName,
                                    String executorKind,
                                    Integer corePoolSize,
                                    Integer maximumPoolSize,
                                    Long keepAliveSeconds,
                                    Boolean allowCoreThreadTimeOut,
                                    Integer queueCapacity,
                                    String operator);

    DtpPublishOutcome publishBatchResize(String appName,
                                         String executorName,
                                         String executorKind,
                                         Integer corePoolSize,
                                         Integer maximumPoolSize,
                                         Long keepAliveSeconds,
                                         Boolean allowCoreThreadTimeOut,
                                         Integer queueCapacity,
                                         String operator);

    DtpPublishOutcome publishVirtualLimit(String appName,
                                          String instanceId,
                                          String executorName,
                                          Integer concurrencyLimit,
                                          String operator);

    List<DtpMetricSeries> queryMetrics(String appName,
                                       String instanceId,
                                       String executorName,
                                       String range,
                                       String step);

    AuditPage queryAuditRecords(String appName,
                                String instanceId,
                                String executorName,
                                String operator,
                                int page,
                                int size);

    List<DtpAuditRecord> queryRedisAuditEvents(String appName, String utcDate);

    record AuditPage(long total, int page, int size, List<DtpAuditRecord> records) {
    }
}
