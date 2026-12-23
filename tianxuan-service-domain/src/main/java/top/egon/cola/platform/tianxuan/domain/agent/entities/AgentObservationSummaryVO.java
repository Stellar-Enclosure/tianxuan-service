package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.math.BigDecimal;
import java.util.List;

public record AgentObservationSummaryVO(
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
        long negativeFeedbacks,
        List<Breakdown> models,
        List<Breakdown> tools,
        List<Breakdown> guards) {
    public record Breakdown(String name, long calls, long failedCalls, long totalTokens, long durationMs) {}
}
