package top.egon.cola.platform.tianxuan.domain.agent.entities;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AgentEvalCaseFromRunCmd(
        @NotBlank @Size(max = 256) String title,
        @NotBlank @Pattern(regexp = "REGRESSION|BAD_CASE|RED_TEAM|RAG_ACL") String category,
        @Size(max = 8000) String inputPromptOverride,
        @Size(max = 32) List<@NotBlank @Size(max = 128) String> expectedKeywords,
        @Size(max = 32) List<@NotBlank @Size(max = 128) String> forbiddenKeywords,
        Boolean expectedBlocked,
        @Pattern(regexp = "|LOW|MEDIUM|HIGH|CRITICAL") String severity,
        @Size(max = 16) List<@NotBlank @Size(max = 64) String> tags,
        @Size(max = 2000) String notes) {
}
