package top.egon.cola.platform.tianxuan.domain.agent.entities;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AgentRunFeedbackCmd(
        @NotBlank @Pattern(regexp = "UP|DOWN") String rating,
        @Size(max = 64) String category,
        @Size(max = 500) String comment) {
}
