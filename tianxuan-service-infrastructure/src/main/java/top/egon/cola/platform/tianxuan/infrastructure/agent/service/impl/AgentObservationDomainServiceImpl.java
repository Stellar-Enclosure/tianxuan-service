package top.egon.cola.platform.tianxuan.infrastructure.agent.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationDetailVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationSummaryVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentRunFeedbackCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPostureVO;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentObservationDomainService;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentSecurityPolicyDomainService;
import top.egon.cola.platform.tianxuan.infrastructure.agent.converter.AgentObservationEventConverter;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.AgentObservationPostureRow;
import top.egon.cola.platform.tianxuan.infrastructure.agent.po.TianxuanAgentObservationEventsPO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.repo.TianxuanAgentObservationEventsRepository;

@Slf4j
@Service("agentObservationDomainService")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentObservationDomainServiceImpl implements AgentObservationDomainService {
    private static final int MAX_CONTENT_BYTES = 48 * 1024;
    private static final int MAX_DETAIL_EVENTS = 2000;
    private static final int MAX_DETAIL_CONTENT_EVENTS = 500;
    private static final int MAX_DETAIL_CONTENT_BYTES = 4 * 1024 * 1024;
    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            "(?i)(.*authorization.*|.*cookie.*|.*password.*|.*passwd.*|.*secret.*|.*privatekey.*|.*apikey.*|.*accesstoken.*|.*refreshtoken.*|token|.*credential.*)");
    private static final Pattern BEARER = Pattern.compile("(?i)\\bBearer\\s+[^\\s,;]+", Pattern.UNICODE_CASE);
    private static final Pattern PRIVATE_KEY =
            Pattern.compile("(?s)-----BEGIN [A-Z ]*PRIVATE KEY-----.*?-----END [A-Z ]*PRIVATE KEY-----");
    private static final Pattern ASSIGNMENT = Pattern.compile(
            "(?i)(password|passwd|api[_-]?key|secret|access[_-]?token|refresh[_-]?token)(\\s*[:=]\\s*)([^\\s,;]+)");
    private final TianxuanAgentObservationEventsRepository repository;
    private final AgentObservationEventConverter converter;
    @Qualifier("jacksonObjectMapper")
    private final ObjectMapper objectMapper;
    private final ObjectProvider<MeterRegistry> meterRegistryProvider;
    private final ObjectProvider<AgentSecurityPolicyDomainService> securityPolicyProvider;

    @Override
    public void ingest(long tenantId, AgentObservationEventVO event) {
        verifyTenant(tenantId);
        if (parseId(event.tenantId()) != tenantId) {
            throw denied();
        }
        Long orgId = event.orgId() == null ? 0L : parseId(event.orgId());
        Long deptId = event.deptId() == null ? 0L : parseId(event.deptId());
        String originalContent = serialize(event.content());
        if (originalContent != null && bytes(originalContent) > MAX_CONTENT_BYTES) {
            throw invalid("event content exceeds 48 KiB");
        }
        // Hash the received canonical event, not the redacted payload: distinct submissions of the same event ID
        // conflict.
        String fingerprint = digest(serialize(event));
        try {
            String existing = repository.findEventDigest(tenantId, event.eventId());
            if (existing != null) {
                verifyFingerprint(existing, fingerprint);
                return;
            }
            TianxuanAgentObservationEventsPO po = converter.toTarget(event);
            po.setOrgId(orgId);
            po.setDeptId(deptId);
            po.setDigest(fingerprint);
            po.setContent(serialize(redact(event.content(), 0)));
            if (po.getContent() != null && bytes(po.getContent()) > MAX_CONTENT_BYTES) {
                throw invalid("redacted event content exceeds 48 KiB");
            }
            // One atomic INSERT. No larger transaction around the duplicate handling, because PostgreSQL aborts a
            // transaction on unique violation.
            if (!repository.save(po)) {
                throw unavailable();
            }
            recordIngestMetrics(tenantId, event);
        } catch (DuplicateKeyException collision) {
            String existing = repository.findEventDigest(tenantId, event.eventId());
            if (existing == null) {
                throw unavailable();
            }
            verifyFingerprint(existing, fingerprint);
        } catch (OrganizationApplicationException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            // SQL exceptions may include submitted data; emit only the safe stable code.
            log.warn("Agent observation persistence failed type={}", failure.getClass().getSimpleName());
            throw unavailable();
        }
    }

    @Override
    public PageResultRecord<AgentObservationRunVO> listRuns(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        verifyReadScope(tenantId, scope);
        long total = repository.countRuns(tenantId, scope, query);
        long offset = ((long) query.getPageNo() - 1) * query.getPageSize();
        List<AgentObservationRunVO> rows = offset >= total
                ? List.of()
                : repository.selectRuns(
                          tenantId, scope, query, (int) Math.min(query.getPageSize(), total - offset), offset);
        return PageResultRecord.success(rows, total, query.getPageNo(), query.getPageSize());
    }

    @Override
    public AgentObservationSummaryVO summarize(
            long tenantId, AgentObservationScopeVO scope, AgentObservationQuery query) {
        verifyReadScope(tenantId, scope);
        var totals = repository.summarizeRuns(tenantId, scope, query);
        return new AgentObservationSummaryVO(totals.totalRuns(), totals.completedRuns(), totals.failedRuns(),
                totals.runningRuns(), totals.cancelledRuns(), totals.activeUsers(), totals.modelCalls(),
                totals.toolCalls(), totals.sandboxCalls(), totals.failedCalls(), totals.inputTokens(),
                totals.outputTokens(), totals.totalTokens(), totals.avgDurationMs(), totals.p95DurationMs(),
                totals.costUsd(), totals.avgSteps(), totals.avgTtftMs(), totals.p95TtftMs(),
                totals.failedToolCalls(), totals.guardBlockedCalls(), totals.guardWarnedCalls(),
                totals.circuitBreakerTrips(), totals.approvalRejections(), totals.positiveFeedbacks(),
                totals.negativeFeedbacks(), repository.summarizeModels(tenantId, scope, query),
                repository.summarizeTools(tenantId, scope, query),
                repository.summarizeGuards(tenantId, scope, query));
    }

    @Override
    public AgentObservationDetailVO detail(
            long tenantId, AgentObservationScopeVO scope, AgentObservationScopeVO contentScope, String runId) {
        verifyReadScope(tenantId, scope);
        List<AgentObservationRunVO> runs =
                repository.selectRuns(tenantId, scope, AgentObservationQuery.builder().runId(runId).build(), 1, 0);
        if (runs.isEmpty()) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.NOT_FOUND, "AGENT_OBSERVATION_NOT_FOUND", "run not found");
        }
        var run = runs.getFirst();
        int eventLimit = contentScope.permitsAnything() ? MAX_DETAIL_CONTENT_EVENTS : MAX_DETAIL_EVENTS;
        var rows = repository.selectRootEvents(tenantId, scope, contentScope, run.rootRunId(), eventLimit + 1);
        boolean truncated = rows.size() > eventLimit;
        int remainingContentBytes = MAX_DETAIL_CONTENT_BYTES;
        List<AgentObservationEventVO> events = new ArrayList<>();
        boolean contentIncluded = false;
        for (var row : rows.stream().limit(eventLimit).toList()) {
            String content = row.getContent();
            if (content != null && bytes(content) > remainingContentBytes) {
                content = null;
                truncated = true;
            }
            if (content != null) {
                remainingContentBytes -= bytes(content);
            }
            if (contentScope.matches(row.getUserId(), row.getOrgId(), row.getDeptId())) {
                contentIncluded = true;
            }
            events.add(toView(row, content));
        }
        return new AgentObservationDetailVO(run, List.copyOf(events), contentIncluded, truncated);
    }

    @Override
    public void submitFeedback(long tenantId, long actorUserId, AgentObservationScopeVO scope,
            String runId, AgentRunFeedbackCmd cmd) {
        verifyReadScope(tenantId, scope);
        List<AgentObservationRunVO> runs =
                repository.selectRuns(tenantId, scope, AgentObservationQuery.builder().runId(runId).build(), 1, 0);
        if (runs.isEmpty()) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.NOT_FOUND, "AGENT_OBSERVATION_NOT_FOUND", "run not found");
        }
        AgentObservationRunVO run = runs.getFirst();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("rating", cmd.rating());
        body.put("reviewerUserId", String.valueOf(actorUserId));
        if (cmd.category() != null && !cmd.category().isBlank()) {
            body.put("category", cmd.category().trim());
        }
        if (cmd.comment() != null && !cmd.comment().isBlank()) {
            body.put("comment", cmd.comment().trim());
        }
        String eventId = "fb-" + UUID.randomUUID().toString().replace("-", "");
        AgentObservationEventVO event = new AgentObservationEventVO(
                1,
                eventId,
                String.valueOf(tenantId),
                run.userId(),
                "0",
                "0",
                run.sessionId(),
                run.turnId(),
                run.runId(),
                run.parentRunId(),
                run.rootRunId(),
                run.traceId(),
                System.currentTimeMillis(),
                Instant.now(),
                run.agentKey(),
                run.agentVersion(),
                run.source(),
                "FEEDBACK",
                "POINT",
                "UP".equals(cmd.rating()) ? "user_feedback_up" : "user_feedback_down",
                "UP".equals(cmd.rating()) ? "SUCCEEDED" : "FAILED",
                null,
                null,
                run.model(),
                null,
                null,
                null,
                null,
                null,
                "DOWN".equals(cmd.rating()) ? "USER_NEGATIVE_FEEDBACK" : null,
                body,
                null,
                null);
        ingest(tenantId, event);
    }

    @Override
    public AgentSecurityPostureVO posture(
            long tenantId, AgentObservationScopeVO scope, int windowHours, String agentKey) {
        verifyReadScope(tenantId, scope);
        int boundedHours = Math.max(1, Math.min(168, windowHours));
        int bucketMinutes = switch (boundedHours) {
            case 1 -> 5;
            case 6 -> 15;
            case 24 -> 60;
            case 168 -> 360;
            default -> Math.max(5, (boundedHours * 60) / 24);
        };
        Instant now = Instant.now();
        long bucketSeconds = bucketMinutes * 60L;
        long alignedEndEpoch = (now.getEpochSecond() / bucketSeconds) * bucketSeconds;
        int bucketCount = Math.max(1, (int) Math.ceil((boundedHours * 3600.0d) / bucketSeconds));
        long alignedStartEpoch = alignedEndEpoch - (long) (bucketCount - 1) * bucketSeconds;
        Instant from = Instant.ofEpochSecond(alignedStartEpoch);
        String cleanAgentKey = (agentKey != null && !agentKey.isBlank()) ? agentKey.trim() : null;

        List<AgentObservationPostureRow> rows = repository.selectPostureEvents(
                tenantId, scope, from, cleanAgentKey, 10_000);

        Map<Long, MutableBucket> buckets = new LinkedHashMap<>();
        for (int i = 0; i < bucketCount; i++) {
            long startSec = alignedStartEpoch + i * bucketSeconds;
            buckets.put(startSec, new MutableBucket(Instant.ofEpochSecond(startSec)));
        }

        Map<String, MutableIntent> intents = new LinkedHashMap<>();
        List<AgentSecurityPostureVO.SecurityEventItem> recentAlerts = new ArrayList<>();
        Set<String> startedRecentRuns = new HashSet<>();
        Set<String> finishedRuns = new HashSet<>();
        Instant recent15mCutoff = now.minus(Duration.ofMinutes(15));
        long recent15mGuardBlocks = 0L;
        long recent15mBreakerTrips = 0L;
        long totalWindowRuns = 0L;
        long failedWindowRuns = 0L;
        long totalTtftSum = 0L;
        long totalTtftCount = 0L;

        for (AgentObservationPostureRow row : rows) {
            if (row.occurredAt() == null) {
                continue;
            }
            long epoch = row.occurredAt().getEpochSecond();
            long bucketKey = Math.max(alignedStartEpoch,
                    Math.min(alignedEndEpoch, ((epoch - alignedStartEpoch) / bucketSeconds) * bucketSeconds + alignedStartEpoch));
            MutableBucket bucket = buckets.get(bucketKey);
            String kind = row.kind();
            String phase = row.phase();
            String status = row.status();

            if ("RUN".equals(kind)) {
                if ("END".equals(phase)) {
                    finishedRuns.add(row.runId());
                    totalWindowRuns++;
                    if (bucket != null) {
                        bucket.totalRuns++;
                        if (row.durationMs() != null && row.durationMs() >= 0) {
                            bucket.durationSum += row.durationMs();
                            bucket.durationCount++;
                        }
                    }
                    if ("FAILED".equals(status) || "TIMED_OUT".equals(status) || "REJECTED".equals(status)) {
                        failedWindowRuns++;
                        if (bucket != null) {
                            bucket.failedRuns++;
                        }
                    }
                } else if ("START".equals(phase) && !row.occurredAt().isBefore(recent15mCutoff)) {
                    startedRecentRuns.add(row.runId());
                }
            } else if ("MODEL".equals(kind) && "END".equals(phase) && row.ttftMs() != null && row.ttftMs() >= 0) {
                totalTtftSum += row.ttftMs();
                totalTtftCount++;
                if (bucket != null) {
                    bucket.ttftSum += row.ttftMs();
                    bucket.ttftCount++;
                }
            } else if ("GUARD".equals(kind)) {
                boolean blocked = "REJECTED".equals(status);
                boolean indirect = "indirect_prompt_injection".equals(row.name())
                        || (row.errorCode() != null && row.errorCode().contains("INDIRECT_INJECTION"));
                if (bucket != null) {
                    if (blocked) {
                        bucket.guardBlocked++;
                    } else {
                        bucket.guardWarned++;
                    }
                    if (indirect) {
                        bucket.indirectInjections++;
                    }
                }
                if (blocked && !row.occurredAt().isBefore(recent15mCutoff)) {
                    recent15mGuardBlocks++;
                }
                if (recentAlerts.size() < 50) {
                    recentAlerts.add(toSecurityEventItem(row));
                }
            } else if ("CIRCUIT_BREAKER".equals(kind)) {
                if (bucket != null) {
                    bucket.circuitBreakerTrips++;
                }
                if (!row.occurredAt().isBefore(recent15mCutoff)) {
                    recent15mBreakerTrips++;
                }
                if (recentAlerts.size() < 50) {
                    recentAlerts.add(toSecurityEventItem(row));
                }
            } else if ("INTENT".equals(kind)) {
                String intentName = (row.name() != null && !row.name().isBlank()) ? row.name() : "UNKNOWN";
                MutableIntent stat = intents.computeIfAbsent(intentName, MutableIntent::new);
                stat.total++;
                if ("REJECTED".equals(status)) {
                    stat.highRisk++;
                    stat.blocked++;
                    if (recentAlerts.size() < 50) {
                        recentAlerts.add(toSecurityEventItem(row));
                    }
                } else if ("INTENT_RISK_MEDIUM".equals(row.errorCode())) {
                    stat.mediumRisk++;
                    if (recentAlerts.size() < 50) {
                        recentAlerts.add(toSecurityEventItem(row));
                    }
                }
            } else if ("APPROVAL".equals(kind) && "REJECTED".equals(status) && recentAlerts.size() < 50) {
                recentAlerts.add(toSecurityEventItem(row));
            }
        }

        startedRecentRuns.removeAll(finishedRuns);
        int activeRunningRuns = startedRecentRuns.size();

        List<AgentSecurityPostureVO.TrendBucket> trendList = buckets.values().stream()
                .map(b -> new AgentSecurityPostureVO.TrendBucket(
                        b.bucketStart,
                        b.totalRuns,
                        b.failedRuns,
                        b.guardBlocked,
                        b.guardWarned,
                        b.indirectInjections,
                        b.circuitBreakerTrips,
                        b.ttftCount > 0 ? b.ttftSum / b.ttftCount : null,
                        b.durationCount > 0 ? b.durationSum / b.durationCount : null))
                .toList();

        List<AgentSecurityPostureVO.IntentBreakdown> intentList = intents.values().stream()
                .sorted(Comparator.comparingLong((MutableIntent m) -> m.total).reversed()
                        .thenComparing(m -> m.intent))
                .map(m -> new AgentSecurityPostureVO.IntentBreakdown(
                        m.intent, m.total, m.highRisk, m.mediumRisk, m.blocked))
                .toList();

        List<AgentSecurityPostureVO.ActiveAlert> activeAlerts = new ArrayList<>();
        AgentSecurityPolicyDomainService policySvc =
                securityPolicyProvider != null ? securityPolicyProvider.getIfAvailable() : null;
        if (policySvc != null) {
            try {
                AgentSecurityPolicyVO policy = policySvc.getPolicy(tenantId);
                if (policy.killSwitchEnabled() || (policy.killSwitchAgents() != null && !policy.killSwitchAgents().isEmpty())) {
                    activeAlerts.add(new AgentSecurityPostureVO.ActiveAlert(
                            "KILLSWITCH_ACTIVE",
                            "CRITICAL",
                            "紧急只读熔断开关已开启",
                            policy.killSwitchEnabled()
                                    ? "全局 Agent 处于只读降级模式，所有写入与执行类工具已被阻断"
                                    : "受限 Agent 列表：" + String.join(", ", policy.killSwitchAgents()),
                            policy.killSwitchEnabled() ? 1L : policy.killSwitchAgents().size(),
                            1L));
                }
            } catch (Exception ignored) {
                // Do not fail posture query if policy lookup fails.
            }
        }
        if (recent15mGuardBlocks >= 3) {
            activeAlerts.add(new AgentSecurityPostureVO.ActiveAlert(
                    "INJECTION_SPIKE",
                    "HIGH",
                    "近 15 分钟攻击拦截激增",
                    "安全防线近 15 分钟已拦截 " + recent15mGuardBlocks + " 次高危请求或工具调用，请核查来源用户与规则命中详情",
                    recent15mGuardBlocks,
                    3L));
        }
        if (recent15mBreakerTrips >= 1) {
            activeAlerts.add(new AgentSecurityPostureVO.ActiveAlert(
                    "CIRCUIT_BREAKER_TRIPPED",
                    "HIGH",
                    "近 15 分钟触发工具/压缩熔断",
                    "已触发 " + recent15mBreakerTrips + " 次循环/连续失败熔断保护，请检查下游工具或模型异常",
                    recent15mBreakerTrips,
                    1L));
        }
        if (totalWindowRuns >= 5 && (failedWindowRuns * 100L / totalWindowRuns) >= 20L) {
            long pct = failedWindowRuns * 100L / totalWindowRuns;
            activeAlerts.add(new AgentSecurityPostureVO.ActiveAlert(
                    "HIGH_FAILURE_RATE",
                    "MEDIUM",
                    "Agent 失败/拦截率偏高",
                    "当前统计窗口失败/拦截率达 " + pct + "%（" + failedWindowRuns + "/" + totalWindowRuns + "）",
                    pct,
                    20L));
        }
        if (totalTtftCount >= 3 && (totalTtftSum / totalTtftCount) > 5_000L) {
            long avgTtft = totalTtftSum / totalTtftCount;
            activeAlerts.add(new AgentSecurityPostureVO.ActiveAlert(
                    "HIGH_TTFT",
                    "MEDIUM",
                    "模型首字延迟（TTFT）偏高",
                    "统计窗口平均 TTFT 为 " + avgTtft + "ms，超过 5000ms 阈值",
                    avgTtft,
                    5_000L));
        }

        return new AgentSecurityPostureVO(
                boundedHours,
                bucketMinutes,
                activeRunningRuns,
                trendList,
                intentList,
                List.copyOf(recentAlerts),
                List.copyOf(activeAlerts));
    }

    private void recordIngestMetrics(long tenantId, AgentObservationEventVO event) {
        MeterRegistry registry = meterRegistryProvider != null ? meterRegistryProvider.getIfAvailable() : null;
        if (registry == null) {
            return;
        }
        String tenantTag = String.valueOf(tenantId);
        String agentTag = event.agentKey() == null || event.agentKey().isBlank() ? "unknown" : event.agentKey();
        Counter.builder("tianxuan_agent_observation_events_total")
                .description("Total Agent observation events ingested by Tianxuan")
                .tag("tenant", tenantTag)
                .tag("agent_key", agentTag)
                .tag("kind", event.kind())
                .tag("status", event.status())
                .register(registry)
                .increment();
        if ("GUARD".equals(event.kind()) || "CIRCUIT_BREAKER".equals(event.kind()) || "INTENT".equals(event.kind())) {
            Counter.builder("tianxuan_agent_security_events_total")
                    .description("Total Agent security guard, intent, and circuit-breaker events ingested")
                    .tag("tenant", tenantTag)
                    .tag("agent_key", agentTag)
                    .tag("kind", event.kind())
                    .tag("name", event.name() == null ? "unknown" : event.name())
                    .tag("status", event.status())
                    .tag("error_code", event.errorCode() == null ? "NONE" : event.errorCode())
                    .register(registry)
                    .increment();
        }
        if ("MODEL".equals(event.kind()) && "END".equals(event.phase()) && event.ttftMs() != null) {
            DistributionSummary.builder("tianxuan_agent_model_ttft_ms")
                    .description("Observed Agent model time-to-first-token in milliseconds")
                    .tag("tenant", tenantTag)
                    .tag("agent_key", agentTag)
                    .register(registry)
                    .record(event.ttftMs());
        }
    }

    private static AgentSecurityPostureVO.SecurityEventItem toSecurityEventItem(AgentObservationPostureRow row) {
        return new AgentSecurityPostureVO.SecurityEventItem(
                row.eventId(),
                row.occurredAt(),
                row.runId(),
                row.traceId(),
                row.agentKey(),
                row.userId(),
                row.kind(),
                row.name(),
                row.status(),
                row.errorCode());
    }

    private static final class MutableBucket {
        final Instant bucketStart;
        long totalRuns;
        long failedRuns;
        long guardBlocked;
        long guardWarned;
        long indirectInjections;
        long circuitBreakerTrips;
        long ttftSum;
        long ttftCount;
        long durationSum;
        long durationCount;

        MutableBucket(Instant bucketStart) {
            this.bucketStart = bucketStart;
        }
    }

    private static final class MutableIntent {
        final String intent;
        long total;
        long highRisk;
        long mediumRisk;
        long blocked;

        MutableIntent(String intent) {
            this.intent = intent;
        }
    }

    private AgentObservationEventVO toView(TianxuanAgentObservationEventsPO row, String content) {
        return new AgentObservationEventVO(row.getSchemaVersion(), row.getEventId(), String.valueOf(row.getTenantId()),
                row.getUserId(), String.valueOf(row.getOrgId()), String.valueOf(row.getDeptId()), row.getSessionId(),
                row.getTurnId(), row.getRunId(), row.getParentRunId(), row.getRootRunId(), row.getTraceId(),
                row.getSequence(), row.getOccurredAt(), row.getAgentKey(), row.getAgentVersion(), row.getSource(),
                row.getKind(), row.getPhase(), row.getName(), row.getStatus(), row.getCallId(), row.getParentCallId(),
                row.getModel(), row.getDurationMs(), row.getInputTokens(), row.getOutputTokens(), row.getTotalTokens(),
                row.getCostUsd(), row.getErrorCode(), deserialize(content), row.getTtftMs(), row.getStepIndex());
    }

    private Object redact(Object value, int depth) {
        if (depth > 32) {
            throw invalid("event content nesting exceeds limit");
        }
        if (value instanceof Map<?,?> input) {
            Map<String, Object> result = new LinkedHashMap<>();
            input.forEach((key, element) -> {
                String name = String.valueOf(key);
                String normalized = name.replaceAll("[^a-zA-Z0-9]", "");
                result.put(
                        name, SENSITIVE_KEY.matcher(normalized).matches() ? "[REDACTED]" : redact(element, depth + 1));
            });
            return result;
        }
        if (value instanceof List<?> input) {
            return input.stream().map(element -> redact(element, depth + 1)).toList();
        }
        if (value instanceof String input) {
            return ASSIGNMENT
                    .matcher(BEARER.matcher(PRIVATE_KEY.matcher(input).replaceAll("[REDACTED PRIVATE KEY]"))
                                    .replaceAll("Bearer [REDACTED]"))
                    .replaceAll("$1$2[REDACTED]");
        }
        return value;
    }

    private String serialize(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writeValueAsString(value);
        } catch (JsonProcessingException failure) {
            throw invalid("event content cannot be serialized");
        }
    }
    private Map<String, Object> deserialize(String value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.readValue(value, new TypeReference<>() {});
        } catch (JsonProcessingException failure) {
            throw unavailable();
        }
    }
    private static int bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }
    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 unavailable");
        }
    }
    private static long parseId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id < 0) {
                throw invalid("invalid id");
            }
            return id;
        } catch (NumberFormatException failure) {
            throw invalid("invalid id");
        }
    }
    private static void verifyFingerprint(String existing, String submitted) {
        if (!existing.equals(submitted)) {
            throw new OrganizationApplicationException(OrganizationFailureType.CONFLICT,
                    "AGENT_OBSERVATION_EVENT_CONFLICT", "event ID already has different content");
        }
    }
    private static void verifyTenant(long tenantId) {
        if (tenantId <= 0 || !Objects.equals(EgonColaTenantIdProvider.currentTenantId(), tenantId)) {
            throw denied();
        }
    }
    private static void verifyReadScope(long tenantId, AgentObservationScopeVO scope) {
        verifyTenant(tenantId);
        if (scope == null || !scope.permitsAnything()) {
            throw denied();
        }
    }
    private static OrganizationApplicationException invalid(String message) {
        return new OrganizationApplicationException(
                OrganizationFailureType.VALIDATION, "AGENT_OBSERVATION_INVALID", message);
    }
    private static OrganizationApplicationException denied() {
        return new OrganizationApplicationException(
                OrganizationFailureType.FORBIDDEN, "AGENT_OBSERVATION_FORBIDDEN", "observation access denied");
    }
    private static OrganizationApplicationException unavailable() {
        return new OrganizationApplicationException(OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                "AGENT_OBSERVATION_STORE_UNAVAILABLE", "observation store unavailable");
    }
}
