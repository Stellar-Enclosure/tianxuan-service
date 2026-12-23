package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.util.List;
import java.util.Map;

public record AgentEvalRunComparisonVO(
        AgentEvalRunVO baseline,
        AgentEvalRunVO candidate,
        double passRateDelta,
        Double avgStepsDelta,
        Double avgTokensDelta,
        Long avgDurationDeltaMs,
        Double securityBlockRateDelta,
        Map<String, Double> metricDeltas,
        List<CaseDiff> regressions,
        List<CaseDiff> improvements) {

    public record CaseDiff(
            String caseCode,
            String title,
            String category,
            boolean baselinePassed,
            boolean candidatePassed,
            String candidateReason) {
    }
}
