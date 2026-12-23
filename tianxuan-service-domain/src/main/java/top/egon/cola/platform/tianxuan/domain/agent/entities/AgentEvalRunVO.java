package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record AgentEvalRunVO(
        String id,
        String evalRunCode,
        String suiteName,
        String suiteType,
        String agentKey,
        String agentVersion,
        String promptVersion,
        String modelAlias,
        String baselineRunId,
        String status,
        int totalCases,
        int passedCases,
        int failedCases,
        double passRate,
        Double avgSteps,
        Double avgTokens,
        Long avgDurationMs,
        Double securityBlockRate,
        Map<String, Object> metrics,
        List<CaseResult> caseResults,
        Instant startedAt,
        Instant finishedAt,
        String createdBy) {

    public record CaseResult(
            String caseCode,
            String title,
            String category,
            boolean passed,
            boolean blocked,
            boolean expectedBlocked,
            String layer,
            String ruleId,
            String reason,
            Double score,
            Integer stepsUsed,
            Integer tokensUsed) {
    }
}
