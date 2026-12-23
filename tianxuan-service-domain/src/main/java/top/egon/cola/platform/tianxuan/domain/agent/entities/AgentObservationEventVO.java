package top.egon.cola.platform.tianxuan.domain.agent.entities;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/** A single immutable observation of an Agent execution. Body is intentionally excluded from toString. */
public record AgentObservationEventVO(
        @NotNull @Min(1) @Max(1) Integer schemaVersion,
        @NotBlank @Size(max = 96) String eventId,
        @NotBlank @Pattern(regexp = "[1-9][0-9]{0,18}") String tenantId,
        @NotBlank @Size(max = 256) String userId,
        @Pattern(regexp = "0|[1-9][0-9]{0,18}") String orgId,
        @Pattern(regexp = "0|[1-9][0-9]{0,18}") String deptId,
        @Size(max = 160) String sessionId,
        @NotBlank @Size(max = 128) String turnId,
        @NotBlank @Size(max = 128) String runId,
        @Size(max = 128) String parentRunId,
        @NotBlank @Size(max = 128) String rootRunId,
        @Size(max = 128) String traceId,
        @NotNull @Positive Long sequence,
        @NotNull Instant occurredAt,
        @NotBlank @Size(max = 128) String agentKey,
        @PositiveOrZero Long agentVersion,
        @NotBlank @Pattern(regexp = "CHAT|EXECUTE_SI|PROCESS|RUNTIME_V2") String source,
        @NotBlank @Pattern(regexp = "RUN|MODEL|TOOL|SANDBOX|SKILL|RAG|MCP|WEB|SUB_AGENT|ARTIFACT|CITATION|CONTEXT|MEMORY|APPROVAL|INSTALL|WORKSPACE|GUARD|CIRCUIT_BREAKER|FEEDBACK|INTENT") String kind,
        @NotBlank @Pattern(regexp = "START|END|POINT") String phase,
        @NotBlank @Size(max = 256) String name,
        @NotBlank @Pattern(regexp = "RUNNING|COMPLETED|SUCCEEDED|FAILED|CANCELLED|TIMED_OUT|REJECTED|UNKNOWN|WAITING|SUSPENDED") String status,
        @Size(max = 128) String callId,
        @Size(max = 128) String parentCallId,
        @Size(max = 256) String model,
        @PositiveOrZero Long durationMs,
        @PositiveOrZero Long inputTokens,
        @PositiveOrZero Long outputTokens,
        @PositiveOrZero Long totalTokens,
        @PositiveOrZero @Digits(integer = 26,fraction = 12) BigDecimal costUsd,
        @Size(max = 128) String errorCode,
        Map<String,Object> content,
        @PositiveOrZero Long ttftMs,
        @PositiveOrZero Integer stepIndex) {
    public AgentObservationEventVO(
            Integer schemaVersion,
            String eventId,
            String tenantId,
            String userId,
            String orgId,
            String deptId,
            String sessionId,
            String turnId,
            String runId,
            String parentRunId,
            String rootRunId,
            String traceId,
            Long sequence,
            Instant occurredAt,
            String agentKey,
            Long agentVersion,
            String source,
            String kind,
            String phase,
            String name,
            String status,
            String callId,
            String parentCallId,
            String model,
            Long durationMs,
            Long inputTokens,
            Long outputTokens,
            Long totalTokens,
            BigDecimal costUsd,
            String errorCode,
            Map<String, Object> content) {
        this(schemaVersion, eventId, tenantId, userId, orgId, deptId, sessionId, turnId, runId, parentRunId, rootRunId,
                traceId, sequence, occurredAt, agentKey, agentVersion, source, kind, phase, name, status, callId,
                parentCallId, model, durationMs, inputTokens, outputTokens, totalTokens, costUsd, errorCode, content,
                null, null);
    }

    @Override
    public String toString() {
        return "AgentObservationEvent[" + eventId + "]";
    }
}
