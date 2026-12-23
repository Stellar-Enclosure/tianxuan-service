package top.egon.cola.platform.tianxuan.domain.agent.entities;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AgentEvalCaseUpsertCmd(
        @Size(max = 96) String caseCode,
        @NotBlank @Size(max = 256) String title,
        @NotBlank @Pattern(regexp = "REGRESSION|BAD_CASE|RED_TEAM|RAG_ACL") String category,
        @NotBlank @Size(max = 128) String agentKey,
        @Size(max = 128) String sourceRunId,
        @NotBlank @Size(max = 8000) String inputPrompt,
        @Size(max = 32) List<@NotBlank @Size(max = 128) String> expectedTools,
        @Size(max = 32) List<@NotBlank @Size(max = 128) String> expectedKeywords,
        @Size(max = 32) List<@NotBlank @Size(max = 128) String> forbiddenKeywords,
        Boolean expectedBlocked,
        @Min(1) @Max(64) Integer maxSteps,
        @Min(256) @Max(256000) Integer maxTokens,
        @Pattern(regexp = "|LOW|MEDIUM|HIGH|CRITICAL") String severity,
        @Size(max = 16) List<@NotBlank @Size(max = 64) String> tags,
        @Size(max = 2000) String notes,
        @Pattern(regexp = "|ACTIVE|ARCHIVED") String status) {
}
