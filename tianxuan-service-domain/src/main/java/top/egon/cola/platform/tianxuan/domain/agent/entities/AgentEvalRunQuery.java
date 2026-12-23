package top.egon.cola.platform.tianxuan.domain.agent.entities;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
public class AgentEvalRunQuery {
    @Pattern(regexp = "|OFFLINE_REGRESSION|RED_TEAM|RAG_EVAL|SHADOW_COMPARE")
    private String suiteType;
    @Size(max = 128)
    private String agentKey;
    @Pattern(regexp = "|COMPLETED|FAILED|RUNNING")
    private String status;
    @Min(1)
    @Builder.Default
    private int pageNo = 1;
    @Min(1)
    @Max(200)
    @Builder.Default
    private int pageSize = 20;
}
