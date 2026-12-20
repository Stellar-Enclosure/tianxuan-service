package top.egon.cola.platform.tianxuan.domain.agent.entities;
import jakarta.validation.constraints.*;
import lombok.*;
import lombok.experimental.Accessors;
import java.time.Instant;
/** Run filters; date bounds apply to the run start, other event filters identify runs without shrinking totals. */
@Data @NoArgsConstructor @AllArgsConstructor @Builder @Accessors(chain=true)
public class AgentObservationQuery {
    @Size(max=160) private String sessionId;
    @Size(max=128) private String agentKey;
    @Size(max=256) private String userId;
    @Pattern(regexp="RUNNING|COMPLETED|SUCCEEDED|FAILED|CANCELLED|TIMED_OUT|REJECTED|UNKNOWN|WAITING|SUSPENDED") private String status;
    @Size(max=128) private String traceId;
    @Size(max=128) private String runId;
    private Instant from;
    private Instant to;
    @Pattern(regexp="RUN|MODEL|TOOL|SANDBOX|SKILL|RAG|MCP|WEB|SUB_AGENT|ARTIFACT|CITATION|CONTEXT|MEMORY|APPROVAL|INSTALL|WORKSPACE") private String kind;
    @Size(max=256) private String model;
    @Size(max=256) private String toolName;
    @Min(1) @Max(1000000) @Builder.Default private int pageNo=1;
    @Min(1) @Max(200) @Builder.Default private int pageSize=50;
}
