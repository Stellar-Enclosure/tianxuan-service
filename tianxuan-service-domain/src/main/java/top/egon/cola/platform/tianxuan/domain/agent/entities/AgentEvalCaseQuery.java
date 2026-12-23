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
public class AgentEvalCaseQuery {
    @Pattern(regexp = "|REGRESSION|BAD_CASE|RED_TEAM|RAG_ACL")
    private String category;
    @Size(max = 128)
    private String agentKey;
    @Pattern(regexp = "|ACTIVE|ARCHIVED")
    private String status;
    @Size(max = 128)
    private String keyword;
    @Min(1)
    @Builder.Default
    private int pageNo = 1;
    @Min(1)
    @Max(200)
    @Builder.Default
    private int pageSize = 20;
}
