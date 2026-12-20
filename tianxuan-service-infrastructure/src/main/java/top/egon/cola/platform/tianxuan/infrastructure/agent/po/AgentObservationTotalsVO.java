package top.egon.cola.platform.tianxuan.infrastructure.agent.po;
import java.math.BigDecimal;
public record AgentObservationTotalsVO(long totalRuns,long completedRuns,long failedRuns,long runningRuns,long cancelledRuns,
 long activeUsers,long modelCalls,long toolCalls,long sandboxCalls,long failedCalls,long inputTokens,long outputTokens,long totalTokens,
 Long avgDurationMs,BigDecimal costUsd) {}
