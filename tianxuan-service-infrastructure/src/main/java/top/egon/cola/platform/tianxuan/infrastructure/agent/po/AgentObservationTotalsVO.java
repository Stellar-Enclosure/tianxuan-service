package top.egon.cola.platform.tianxuan.infrastructure.agent.po;

import java.math.BigDecimal;

/** Aggregate row projected from the same visible run set as the list. */
public record AgentObservationTotalsVO(
        long totalRuns,
        long completedRuns,
        long failedRuns,
        long runningRuns,
        long cancelledRuns,
        long activeUsers,
        long modelCalls,
        long toolCalls,
        long sandboxCalls,
        long failedCalls,
        long inputTokens,
        long outputTokens,
        long totalTokens,
        Long avgDurationMs,
        Long p95DurationMs,
        BigDecimal costUsd,
        Double avgSteps,
        Long avgTtftMs,
        Long p95TtftMs,
        long failedToolCalls,
        long guardBlockedCalls,
        long guardWarnedCalls,
        long circuitBreakerTrips,
        long approvalRejections,
        long positiveFeedbacks,
        long negativeFeedbacks) {
}
