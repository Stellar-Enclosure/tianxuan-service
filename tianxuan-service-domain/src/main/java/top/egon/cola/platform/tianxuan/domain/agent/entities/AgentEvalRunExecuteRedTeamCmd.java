package top.egon.cola.platform.tianxuan.domain.agent.entities;

import jakarta.validation.constraints.Size;

public record AgentEvalRunExecuteRedTeamCmd(
        @Size(max = 256) String suiteName,
        @Size(max = 128) String agentKey,
        @Size(max = 64) String agentVersion,
        @Size(max = 64) String promptVersion,
        @Size(max = 128) String modelAlias) {
}
