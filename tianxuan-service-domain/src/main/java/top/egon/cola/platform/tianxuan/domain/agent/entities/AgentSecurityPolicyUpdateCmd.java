package top.egon.cola.platform.tianxuan.domain.agent.entities;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Command to update live per-tenant Agent runtime security &amp; intent-guard policy. */
public record AgentSecurityPolicyUpdateCmd(
        boolean enabled,
        boolean inputInjectionGuardEnabled,
        boolean blockOnHighRiskInjection,
        boolean semanticIntentGuardEnabled,
        @NotBlank @Pattern(regexp = "OFF|ADAPTIVE|ALWAYS") String semanticMode,
        boolean semanticBlockOnHighRisk,
        boolean semanticDowngradeMediumToReadOnly,
        boolean intentToolPruningEnabled,
        @Min(500) @Max(15000) int semanticTimeoutMs,
        boolean indirectInjectionGuardEnabled,
        boolean blockIndirectInjectionOutput,
        boolean toolArgumentGuardEnabled,
        boolean blockSecretExfiltrationInTools,
        boolean outputSecretRedactionEnabled,
        boolean outputPiiRedactionEnabled,
        boolean killSwitchEnabled,
        @Size(max = 64) List<@NotBlank @Size(max = 128) String> killSwitchAgents,
        @Size(max = 64) List<@NotBlank @Size(max = 128) String> blockedTools,
        @Size(max = 64) List<@NotBlank @Size(max = 256) String> customBlockedPatterns,
        @Min(2) @Max(50) int toolMaxRepeatedCalls,
        @Min(2) @Max(50) int toolMaxConsecutiveFailures) {
}
