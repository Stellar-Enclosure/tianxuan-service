package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.util.List;

public record AgentObservationDetailVO(
        AgentObservationRunVO run,
        List<AgentObservationEventVO> events,
        boolean contentIncluded,
        boolean truncated) {
}
