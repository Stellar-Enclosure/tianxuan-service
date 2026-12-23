package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.math.BigDecimal;
import java.time.Instant;

public record AgentObservationRunVO(
        String runId,
        String rootRunId,
        String parentRunId,
        String sessionId,
        String turnId,
        String userId,
        String agentKey,
        Long agentVersion,
        String source,
        String model,
        String status,
        String traceId,
        Instant startedAt,
        Instant finishedAt,
        Long durationMs,
        long modelCalls,
        long toolCalls,
        long sandboxCalls,
        long failedCalls,
        long inputTokens,
        long outputTokens,
        long totalTokens,
        BigDecimal costUsd,
        long eventCount,
        Long avgTtftMs,
        long guardBlockedCalls,
        long circuitBreakerTrips,
        long positiveFeedbacks,
        long negativeFeedbacks) {
}
