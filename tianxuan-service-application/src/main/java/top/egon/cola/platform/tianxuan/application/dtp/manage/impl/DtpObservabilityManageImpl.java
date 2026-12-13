package top.egon.cola.platform.tianxuan.application.dtp.manage.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import top.egon.cola.platform.tianxuan.application.dtp.manage.DtpObservabilityManage;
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
import java.util.regex.Pattern;

@Service("dtpObservabilityManage")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DtpObservabilityManageImpl implements DtpObservabilityManage {

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[A-Za-z0-9._@/-]{1,128}$");
    private static final Pattern UTC_DATE = Pattern.compile("^\\d{8}$");
    private static final Set<String> RESIZABLE_KINDS = Set.of(
            "PLATFORM_THREAD_POOL",
            "SPRING_THREAD_POOL_TASK_EXECUTOR"
    );

    @Qualifier("dtpGovernanceDomainService")
    private final DtpGovernanceDomainService domainService;

    @Override
    public DtpOverviewReport getOverviewReport() {
        return domainService.buildOverviewReport();
    }

    @Override
    public Set<String> listApps() {
        return domainService.listApps();
    }

    @Override
    public Set<String> listInstances(String appName) {
        requireSafeIdentifier("appName", appName);
        return domainService.listInstances(appName);
    }

    @Override
    public List<DtpExecutorSnapshot> listExecutors(String appName, String instanceId) {
        requireSafeIdentifier("appName", appName);
        requireSafeIdentifier("instanceId", instanceId);
        return domainService.listExecutors(appName, instanceId);
    }

    @Override
    public Optional<DtpExecutorSnapshot> getExecutor(String appName, String instanceId, String executorName) {
        requireSafeIdentifier("appName", appName);
        requireSafeIdentifier("instanceId", instanceId);
        requireSafeIdentifier("executorName", executorName);
        return domainService.getExecutor(appName, instanceId, executorName);
    }

    @Override
    public DtpPublishOutcome resizeExecutor(ResizeDtpExecutorCommand command) {
        validateResize(command, true);
        return domainService.publishResize(
                command.getAppName(),
                command.getInstanceId(),
                command.getExecutorName(),
                command.getExecutorKind(),
                command.getCorePoolSize(),
                command.getMaximumPoolSize(),
                command.getKeepAliveSeconds(),
                command.getAllowCoreThreadTimeOut(),
                command.getQueueCapacity(),
                command.getOperator()
        );
    }

    @Override
    public DtpPublishOutcome batchResizeExecutor(ResizeDtpExecutorCommand command) {
        validateResize(command, false);
        return domainService.publishBatchResize(
                command.getAppName(),
                command.getExecutorName(),
                command.getExecutorKind(),
                command.getCorePoolSize(),
                command.getMaximumPoolSize(),
                command.getKeepAliveSeconds(),
                command.getAllowCoreThreadTimeOut(),
                command.getQueueCapacity(),
                command.getOperator()
        );
    }

    @Override
    public DtpPublishOutcome updateVirtualLimit(UpdateDtpVirtualLimitCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("virtual limit command must not be null");
        }
        requireSafeIdentifier("appName", command.getAppName());
        requireSafeIdentifier("instanceId", command.getInstanceId());
        requireSafeIdentifier("executorName", command.getExecutorName());
        if (command.getConcurrencyLimit() == null || command.getConcurrencyLimit() <= 0) {
            throw new IllegalArgumentException("concurrencyLimit must be positive");
        }
        return domainService.publishVirtualLimit(
                command.getAppName(),
                command.getInstanceId(),
                command.getExecutorName(),
                command.getConcurrencyLimit(),
                StringUtils.hasText(command.getOperator()) ? command.getOperator() : "system"
        );
    }

    @Override
    public List<DtpMetricSeries> queryMetrics(DtpMetricsQuery query) {
        if (query == null) {
            throw new IllegalArgumentException("metrics query must not be null");
        }
        requireSafeIdentifier("appName", query.getAppName());
        if (StringUtils.hasText(query.getInstanceId())) {
            requireSafeIdentifier("instanceId", query.getInstanceId());
        }
        requireSafeIdentifier("executorName", query.getExecutorName());
        return domainService.queryMetrics(
                query.getAppName(),
                query.getInstanceId(),
                query.getExecutorName(),
                query.getRange(),
                query.getStep()
        );
    }

    @Override
    public DtpGovernanceDomainService.AuditPage queryAuditRecords(DtpAuditQuery query) {
        DtpAuditQuery effective = query == null ? new DtpAuditQuery() : query;
        int page = Math.max(1, effective.getPage());
        int size = Math.min(100, Math.max(1, effective.getSize()));
        return domainService.queryAuditRecords(
                effective.getAppName(),
                effective.getInstanceId(),
                effective.getExecutorName(),
                effective.getOperator(),
                page,
                size
        );
    }

    @Override
    public List<DtpAuditRecord> queryRedisAuditEvents(String appName, String utcDate) {
        requireSafeIdentifier("appName", appName);
        if (utcDate == null || !UTC_DATE.matcher(utcDate).matches()) {
            throw new IllegalArgumentException("date must match yyyyMMdd (UTC)");
        }
        return domainService.queryRedisAuditEvents(appName, utcDate);
    }

    private void validateResize(ResizeDtpExecutorCommand command, boolean requireInstanceId) {
        if (command == null) {
            throw new IllegalArgumentException("resize command must not be null");
        }
        requireSafeIdentifier("appName", command.getAppName());
        if (requireInstanceId) {
            requireSafeIdentifier("instanceId", command.getInstanceId());
        }
        requireSafeIdentifier("executorName", command.getExecutorName());
        if (!RESIZABLE_KINDS.contains(command.getExecutorKind())) {
            throw new IllegalArgumentException("executorKind must be PLATFORM_THREAD_POOL or SPRING_THREAD_POOL_TASK_EXECUTOR");
        }
        if (command.getCorePoolSize() == null || command.getCorePoolSize() <= 0) {
            throw new IllegalArgumentException("corePoolSize must be positive");
        }
        if (command.getMaximumPoolSize() == null || command.getMaximumPoolSize() <= 0) {
            throw new IllegalArgumentException("maximumPoolSize must be positive");
        }
        if (command.getCorePoolSize() > command.getMaximumPoolSize()) {
            throw new IllegalArgumentException("corePoolSize must be <= maximumPoolSize");
        }
        if (command.getKeepAliveSeconds() != null && command.getKeepAliveSeconds() < 0) {
            throw new IllegalArgumentException("keepAliveSeconds must be >= 0");
        }
        if (Boolean.TRUE.equals(command.getAllowCoreThreadTimeOut())
                && (command.getKeepAliveSeconds() == null || command.getKeepAliveSeconds() <= 0)) {
            throw new IllegalArgumentException("keepAliveSeconds must be positive when allowCoreThreadTimeOut is true");
        }
        if (command.getQueueCapacity() != null && command.getQueueCapacity() <= 0) {
            throw new IllegalArgumentException("queueCapacity must be positive");
        }
    }

    private static void requireSafeIdentifier(String fieldName, String value) {
        if (value == null || !SAFE_IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException(fieldName + " contains invalid characters");
        }
    }
}
