package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.time.Instant;
import java.util.List;

public record AgentEvalCaseVO(
        String id,
        String caseCode,
        String title,
        String category,
        String agentKey,
        String sourceRunId,
        String inputPrompt,
        List<String> expectedTools,
        List<String> expectedKeywords,
        List<String> forbiddenKeywords,
        boolean expectedBlocked,
        int maxSteps,
        int maxTokens,
        String severity,
        List<String> tags,
        String notes,
        String status,
        String createdBy,
        Instant createdAt,
        Instant updatedAt) {
}
