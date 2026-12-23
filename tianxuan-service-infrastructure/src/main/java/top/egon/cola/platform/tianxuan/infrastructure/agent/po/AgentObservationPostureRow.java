package top.egon.cola.platform.tianxuan.infrastructure.agent.po;

import java.time.Instant;

/** Compact ANSI-SQL projection for real-time posture bucketing, intent breakdown, and recent security feed. */
public record AgentObservationPostureRow(
        String eventId,
        Instant occurredAt,
        String runId,
        String traceId,
        String agentKey,
        String userId,
        String kind,
        String phase,
        String name,
        String status,
        String errorCode,
        Long durationMs,
        Long ttftMs) {
}
