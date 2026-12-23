package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.time.Instant;
import java.util.List;

/** Real-time security posture, intent distribution, time-series trends, and anomaly alerts for Agent operations. */
public record AgentSecurityPostureVO(
        int windowHours,
        int bucketMinutes,
        int activeRunningRuns,
        List<TrendBucket> trends,
        List<IntentBreakdown> intents,
        List<SecurityEventItem> recentAlerts,
        List<ActiveAlert> activeAlerts) {

    public record TrendBucket(
            Instant bucketStart,
            long totalRuns,
            long failedRuns,
            long guardBlocked,
            long guardWarned,
            long indirectInjections,
            long circuitBreakerTrips,
            Long avgTtftMs,
            Long avgDurationMs) {
    }

    public record IntentBreakdown(
            String intent,
            long total,
            long highRisk,
            long mediumRisk,
            long blocked) {
    }

    public record SecurityEventItem(
            String eventId,
            Instant occurredAt,
            String runId,
            String traceId,
            String agentKey,
            String userId,
            String kind,
            String name,
            String status,
            String errorCode) {
    }

    public record ActiveAlert(
            String code,
            String severity,
            String title,
            String detail,
            long observedValue,
            long threshold) {
    }
}
