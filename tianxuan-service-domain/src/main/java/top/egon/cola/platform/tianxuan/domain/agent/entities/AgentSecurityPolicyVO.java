package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.time.Instant;
import java.util.List;

/** Live per-tenant Agent runtime security &amp; intent-guard policy synchronized via Redis Cluster to Tianji. */
public record AgentSecurityPolicyVO(
        boolean enabled,
        boolean inputInjectionGuardEnabled,
        boolean blockOnHighRiskInjection,
        boolean semanticIntentGuardEnabled,
        String semanticMode,
        boolean semanticBlockOnHighRisk,
        boolean semanticDowngradeMediumToReadOnly,
        boolean intentToolPruningEnabled,
        int semanticTimeoutMs,
        boolean indirectInjectionGuardEnabled,
        boolean blockIndirectInjectionOutput,
        boolean toolArgumentGuardEnabled,
        boolean blockSecretExfiltrationInTools,
        boolean outputSecretRedactionEnabled,
        boolean outputPiiRedactionEnabled,
        boolean killSwitchEnabled,
        List<String> killSwitchAgents,
        List<String> blockedTools,
        List<String> customBlockedPatterns,
        int toolMaxRepeatedCalls,
        int toolMaxConsecutiveFailures,
        long policyVersion,
        String updatedBy,
        Instant updatedAt,
        boolean redisSynced) {

    public static AgentSecurityPolicyVO defaults(boolean redisSynced) {
        return new AgentSecurityPolicyVO(
                true,
                true,
                true,
                true,
                "ADAPTIVE",
                true,
                true,
                true,
                2500,
                true,
                false,
                true,
                true,
                true,
                false,
                false,
                List.of(),
                List.of(),
                List.of(),
                3,
                5,
                0L,
                null,
                null,
                redisSynced);
    }
}
