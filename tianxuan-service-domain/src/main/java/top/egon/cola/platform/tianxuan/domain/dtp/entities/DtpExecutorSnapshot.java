package top.egon.cola.platform.tianxuan.domain.dtp.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;

/**
 * Domain model representing a live snapshot of a managed executor reported by a business instance.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@Builder
public class DtpExecutorSnapshot {

    private String appName;
    private String instanceId;
    private String executorName;
    private String executorKind;
    private boolean virtual;
    private boolean resizable;
    private Integer corePoolSize;
    private Integer maximumPoolSize;
    private Long keepAliveSeconds;
    private Boolean allowCoreThreadTimeOut;
    private Integer largestPoolSize;
    private Integer activeCount;
    private Integer poolSize;
    private Long taskCount;
    private Long completedTaskCount;
    private String queueType;
    private Integer queueSize;
    private Integer remainingCapacity;
    private Integer queueCapacity;
    private Boolean queueResizable;
    private String rejectedHandlerType;
    private Integer concurrencyLimit;
    private Long runningTasks;
    private Integer availablePermits;
    private Long submittedTasks;
    private Long failedTasks;
    private Long rejectedTasks;
    private Instant reportTime;
}
