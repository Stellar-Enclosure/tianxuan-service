package top.egon.cola.platform.tianxuan.domain.dtp.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;
import java.util.List;

/**
 * Aggregated Dynamic Thread Pool (DTP) governance dashboard report across all registered services.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Accessors(chain = true)
public class DtpOverviewReport {

    private Instant observedAt;
    private int totalApps;
    private int totalInstances;
    private int totalExecutors;
    private int platformExecutors;
    private int virtualExecutors;
    private int resizableExecutors;

    private long totalActiveThreads;
    private long totalPoolSize;
    private long totalCoreThreads;
    private long totalMaxThreads;
    private long totalQueuedTasks;
    private long totalCompletedTasks;
    private long totalRejectedTasks;
    private long totalFailedTasks;

    private List<DtpAppReportItem> appSummaries;
    private List<DtpHotExecutorItem> hotExecutors;
    private List<DtpAuditRecord> recentAudits;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Accessors(chain = true)
    public static class DtpAppReportItem {
        private String appName;
        private int instanceCount;
        private int executorCount;
        private int virtualExecutorCount;
        private long activeThreads;
        private long poolSize;
        private long queuedTasks;
        private long completedTasks;
        private long rejectedTasks;
        private long failedTasks;
        private int maxThreadUtilizationPercent;
        private int maxQueueUtilizationPercent;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Accessors(chain = true)
    public static class DtpHotExecutorItem {
        private String appName;
        private String instanceId;
        private String executorName;
        private String executorKind;
        private boolean virtual;
        private long activeCount;
        private long maxCapacity;
        private int threadUtilizationPercent;
        private long queueSize;
        private long queueCapacity;
        private int queueUtilizationPercent;
        private long rejectedTasks;
        private long failedTasks;
    }
}
