package top.egon.cola.platform.tianxuan.domain.agent.entities;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public record AgentEvalRunImportCmd(
        @NotBlank @Size(max = 256) String suiteName,
        @NotBlank @Pattern(regexp = "OFFLINE_REGRESSION|RED_TEAM|RAG_EVAL|SHADOW_COMPARE") String suiteType,
        @NotBlank @Size(max = 128) String agentKey,
        @Size(max = 64) String agentVersion,
        @Size(max = 64) String promptVersion,
        @Size(max = 128) String modelAlias,
        @Size(max = 32) String baselineRunId,
        @Min(0) Integer totalCases,
        @Min(0) Integer passedCases,
        @Min(0) Integer failedCases,
        @DecimalMin("0.0") @DecimalMax("1.0") Double passRate,
        Double avgSteps,
        Double avgTokens,
        @Min(0) Long avgDurationMs,
        @DecimalMin("0.0") @DecimalMax("1.0") Double securityBlockRate,
        Map<String, Object> metrics,
        @Size(max = 500) List<AgentEvalRunVO.CaseResult> caseResults) {
}
