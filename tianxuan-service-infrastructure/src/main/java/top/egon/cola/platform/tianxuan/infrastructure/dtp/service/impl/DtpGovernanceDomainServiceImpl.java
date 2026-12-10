package top.egon.cola.platform.tianxuan.infrastructure.dtp.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import top.egon.cola.component.common.trace.TraceContext;
import top.egon.cola.component.dtp.domain.model.entity.ExecutorSnapshot;
import top.egon.cola.component.dtp.domain.model.entity.ExecutorUpdateCommand;
import top.egon.cola.component.dtp.domain.model.valobj.ExecutorKind;
import top.egon.cola.component.dtp.registry.IRegistry;
import top.egon.cola.component.dtp.registry.model.DtpAuditEvent;
import top.egon.cola.component.dtp.registry.model.DtpConfigChangeMessage;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpAuditRecord;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpExecutorSnapshot;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpMetricSeries;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpPublishOutcome;
import top.egon.cola.platform.tianxuan.domain.dtp.service.DtpGovernanceDomainService;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.observability.PrometheusDtpMetricsClient;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.po.DtpAuditEventPO;
import top.egon.cola.platform.tianxuan.infrastructure.dtp.repo.DtpAuditEventRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Infrastructure implementation combining DTP Redis control plane, PostgreSQL durable audit repository,
 * and Prometheus/Mimir PromQL time-series queries.
 */
@Slf4j
@Service("dtpGovernanceDomainService")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class DtpGovernanceDomainServiceImpl implements DtpGovernanceDomainService {

    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule());

    @Qualifier("tianxuanDtpRegistry")
    private final IRegistry registry;

    @Qualifier("dtpAuditEventRepository")
    private final DtpAuditEventRepository auditEventRepository;

    @Qualifier("prometheusDtpMetricsClient")
    private final PrometheusDtpMetricsClient prometheusClient;

    @Override
    public Set<String> listApps() {
        return registry.queryApps();
    }

    @Override
    public Set<String> listInstances(String appName) {
        return registry.queryInstances(appName);
    }

    @Override
    public List<DtpExecutorSnapshot> listExecutors(String appName, String instanceId) {
        return registry.querySnapshots(appName, instanceId).stream()
                .map(this::toDomainSnapshot)
                .toList();
    }

    @Override
    public Optional<DtpExecutorSnapshot> getExecutor(String appName, String instanceId, String executorName) {
        return Optional.ofNullable(registry.querySnapshot(appName, instanceId, executorName))
                .map(this::toDomainSnapshot);
    }

    @Override
    public DtpPublishOutcome publishResize(String appName,
                                           String instanceId,
                                           String executorName,
                                           String executorKind,
                                           Integer corePoolSize,
                                           Integer maximumPoolSize,
                                           Long keepAliveSeconds,
                                           Boolean allowCoreThreadTimeOut,
                                           Integer queueCapacity,
                                           String operator) {
        ExecutorKind kind = ExecutorKind.valueOf(executorKind);
        ExecutorSnapshot before = registry.querySnapshot(appName, instanceId, executorName);
        DtpConfigChangeMessage message = buildChangeMessage(appName, instanceId, executorName, kind, operator);
        ExecutorUpdateCommand command = new ExecutorUpdateCommand();
        command.setAppName(appName);
        command.setInstanceId(instanceId);
        command.setExecutorName(executorName);
        command.setExecutorKind(kind);
        command.setCorePoolSize(corePoolSize);
        command.setMaximumPoolSize(maximumPoolSize);
        command.setKeepAliveSeconds(keepAliveSeconds);
        command.setAllowCoreThreadTimeOut(allowCoreThreadTimeOut);
        command.setQueueCapacity(queueCapacity);
        command.setOperator(operator);
        message.setPayload(command);

        long subscribers = registry.publishConfigChangeWithResult(message);
        persistAudit(message, "RESIZE", command, before, subscribers, true, null);
        return DtpPublishOutcome.builder()
                .eventId(message.getMessageId())
                .traceId(TraceContext.getTraceId())
                .appName(appName)
                .instanceId(instanceId)
                .executorName(executorName)
                .subscriberCount(subscribers)
                .targetInstances(1)
                .published(true)
                .build();
    }

    @Override
    public DtpPublishOutcome publishBatchResize(String appName,
                                                String executorName,
                                                String executorKind,
                                                Integer corePoolSize,
                                                Integer maximumPoolSize,
                                                Long keepAliveSeconds,
                                                Boolean allowCoreThreadTimeOut,
                                                Integer queueCapacity,
                                                String operator) {
        Set<String> instances = registry.queryInstances(appName);
        List<String> targets = new ArrayList<>();
        for (String instanceId : instances) {
            if (registry.querySnapshot(appName, instanceId, executorName) != null) {
                targets.add(instanceId);
            }
        }
        long maxSubscribers = 0L;
        String lastEventId = UUID.randomUUID().toString().replace("-", "");
        for (String instanceId : targets) {
            DtpPublishOutcome outcome = publishResize(appName, instanceId, executorName, executorKind,
                    corePoolSize, maximumPoolSize, keepAliveSeconds, allowCoreThreadTimeOut, queueCapacity, operator);
            lastEventId = outcome.getEventId();
            maxSubscribers = Math.max(maxSubscribers, outcome.getSubscriberCount());
        }
        return DtpPublishOutcome.builder()
                .eventId(lastEventId)
                .traceId(TraceContext.getTraceId())
                .appName(appName)
                .instanceId("*")
                .executorName(executorName)
                .subscriberCount(maxSubscribers)
                .targetInstances(targets.size())
                .published(!targets.isEmpty())
                .build();
    }

    @Override
    public DtpPublishOutcome publishVirtualLimit(String appName,
                                                 String instanceId,
                                                 String executorName,
                                                 Integer concurrencyLimit,
                                                 String operator) {
        ExecutorSnapshot before = registry.querySnapshot(appName, instanceId, executorName);
        DtpConfigChangeMessage message = buildChangeMessage(appName, instanceId, executorName,
                ExecutorKind.VIRTUAL_THREAD_PER_TASK, operator);
        ExecutorUpdateCommand command = new ExecutorUpdateCommand();
        command.setAppName(appName);
        command.setInstanceId(instanceId);
        command.setExecutorName(executorName);
        command.setExecutorKind(ExecutorKind.VIRTUAL_THREAD_PER_TASK);
        command.setConcurrencyLimit(concurrencyLimit);
        command.setOperator(operator);
        message.setPayload(command);

        long subscribers = registry.publishConfigChangeWithResult(message);
        persistAudit(message, "VIRTUAL_LIMIT", command, before, subscribers, true, null);
        return DtpPublishOutcome.builder()
                .eventId(message.getMessageId())
                .traceId(TraceContext.getTraceId())
                .appName(appName)
                .instanceId(instanceId)
                .executorName(executorName)
                .subscriberCount(subscribers)
                .targetInstances(1)
                .published(true)
                .build();
    }

    @Override
    public List<DtpMetricSeries> queryMetrics(String appName,
                                              String instanceId,
                                              String executorName,
                                              String range,
                                              String step) {
        return prometheusClient.queryExecutorMetrics(appName, instanceId, executorName, range, step);
    }

    @Override
    public AuditPage queryAuditRecords(String appName,
                                       String instanceId,
                                       String executorName,
                                       String operator,
                                       int page,
                                       int size) {
        Page<DtpAuditEventPO> result = auditEventRepository.queryPage(appName, instanceId, executorName, operator, page, size);
        List<DtpAuditRecord> records = result.getRecords().stream()
                .map(this::toDomainAudit)
                .toList();
        return new AuditPage(result.getTotal(), page, size, records);
    }

    @Override
    public List<DtpAuditRecord> queryRedisAuditEvents(String appName, String utcDate) {
        List<DtpAuditEvent> events = registry.queryAuditEvents(appName, utcDate);
        if (events == null) {
            return List.of();
        }
        return events.stream().map(event -> DtpAuditRecord.builder()
                .eventId(event.getEventId())
                .traceId(event.getTraceId())
                .requestId(event.getRequestId())
                .appName(event.getAppName())
                .instanceId(event.getInstanceId())
                .executorName(event.getExecutorName())
                .executorKind(event.getExecutorKind() == null ? null : event.getExecutorKind().name())
                .operator(event.getOperator())
                .operationType(event.getOperationType())
                .beforeSnapshotJson(toJsonQuietly(event.getBeforeValue()))
                .afterSnapshotJson(toJsonQuietly(event.getAfterValue()))
                .success(event.isSuccess())
                .errorMessage(event.getErrorMessage())
                .occurredAt(event.getCreatedAt())
                .traceUrl(prometheusClient.buildTraceUrl(event.getTraceId()))
                .build()).toList();
    }

    private void persistAudit(DtpConfigChangeMessage message,
                              String operationType,
                              ExecutorUpdateCommand command,
                              ExecutorSnapshot before,
                              long subscribers,
                              boolean success,
                              String errorMessage) {
        try {
            DtpAuditEventPO po = DtpAuditEventPO.builder()
                    .eventId(message.getMessageId())
                    .traceId(TraceContext.getTraceId())
                    .requestId(message.getRequestId())
                    .appName(message.getAppName())
                    .instanceId(message.getInstanceId())
                    .executorName(message.getExecutorName())
                    .executorKind(message.getExecutorKind().name())
                    .operator(message.getOperator())
                    .operationType(operationType)
                    .payloadJson(toJsonQuietly(command))
                    .beforeSnapshotJson(toJsonQuietly(before))
                    .subscriberCount(subscribers)
                    .success(success)
                    .errorMessage(errorMessage)
                    .occurredAt(message.getTimestamp() == null ? Instant.now() : message.getTimestamp())
                    .build();
            auditEventRepository.save(po);
        } catch (RuntimeException e) {
            log.error("持久化 Tianxuan DTP 审计事件到 PostgreSQL 失败 eventId={} cause={}",
                    message.getMessageId(), e.getClass().getSimpleName());
        }
    }

    private DtpConfigChangeMessage buildChangeMessage(String appName,
                                                      String instanceId,
                                                      String executorName,
                                                      ExecutorKind kind,
                                                      String operator) {
        DtpConfigChangeMessage message = new DtpConfigChangeMessage();
        message.setMessageId(UUID.randomUUID().toString().replace("-", ""));
        TraceContext traceContext = TraceContext.currentOrCreate().child();
        message.setTraceparent(traceContext.traceparent());
        message.setTracestate(traceContext.tracestate());
        message.setRequestId(traceContext.requestId());
        message.setAppName(appName);
        message.setInstanceId(instanceId);
        message.setExecutorName(executorName);
        message.setExecutorKind(kind);
        message.setOperator(operator);
        message.setTimestamp(Instant.now());
        return message;
    }

    private DtpExecutorSnapshot toDomainSnapshot(ExecutorSnapshot s) {
        return DtpExecutorSnapshot.builder()
                .appName(s.getAppName())
                .instanceId(s.getInstanceId())
                .executorName(s.getExecutorName())
                .executorKind(s.getExecutorKind() == null ? null : s.getExecutorKind().name())
                .virtual(s.isVirtual())
                .resizable(s.isResizable())
                .corePoolSize(s.getCorePoolSize())
                .maximumPoolSize(s.getMaximumPoolSize())
                .keepAliveSeconds(s.getKeepAliveSeconds())
                .allowCoreThreadTimeOut(s.getAllowCoreThreadTimeOut())
                .largestPoolSize(s.getLargestPoolSize())
                .activeCount(s.getActiveCount())
                .poolSize(s.getPoolSize())
                .taskCount(s.getTaskCount())
                .completedTaskCount(s.getCompletedTaskCount())
                .queueType(s.getQueueType())
                .queueSize(s.getQueueSize())
                .remainingCapacity(s.getRemainingCapacity())
                .queueCapacity(s.getQueueCapacity())
                .queueResizable(s.getQueueResizable())
                .rejectedHandlerType(s.getRejectedHandlerType())
                .concurrencyLimit(s.getConcurrencyLimit())
                .runningTasks(s.getRunningTasks())
                .availablePermits(s.getAvailablePermits())
                .submittedTasks(s.getSubmittedTasks())
                .failedTasks(s.getFailedTasks())
                .rejectedTasks(s.getRejectedTasks())
                .reportTime(s.getReportTime())
                .build();
    }

    private DtpAuditRecord toDomainAudit(DtpAuditEventPO po) {
        return DtpAuditRecord.builder()
                .id(po.getId())
                .eventId(po.getEventId())
                .traceId(po.getTraceId())
                .requestId(po.getRequestId())
                .appName(po.getAppName())
                .instanceId(po.getInstanceId())
                .executorName(po.getExecutorName())
                .executorKind(po.getExecutorKind())
                .operator(po.getOperator())
                .operationType(po.getOperationType())
                .payloadJson(po.getPayloadJson())
                .beforeSnapshotJson(po.getBeforeSnapshotJson())
                .afterSnapshotJson(po.getAfterSnapshotJson())
                .subscriberCount(po.getSubscriberCount())
                .success(Boolean.TRUE.equals(po.getSuccess()))
                .errorMessage(po.getErrorMessage())
                .occurredAt(po.getOccurredAt())
                .traceUrl(prometheusClient.buildTraceUrl(po.getTraceId()))
                .build();
    }

    private static String toJsonQuietly(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return JSON.writeValueAsString(value);
        } catch (Exception e) {
            return null;
        }
    }
}
