package top.egon.cola.platform.tianxuan.infrastructure.agent.service.impl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyUpdateCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyVO;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentSecurityPolicyDomainService;

/**
 * Manages live per-tenant Agent runtime security &amp; intent-guard policies via the shared Redis Cluster
 * control plane ({@code stellar:{agent-sec}:policy:v1:tenant:<tenantId>}) read by Tianji with a 5s TTL.
 * Falls back cleanly to an in-memory map when Redisson is disabled in isolated tests.
 */
@Slf4j
@Service("agentSecurityPolicyDomainService")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentSecurityPolicyDomainServiceImpl implements AgentSecurityPolicyDomainService {

    public static final String POLICY_KEY_PREFIX = "stellar:{agent-sec}:policy:v1:tenant:";

    @Qualifier("tianxuanDtpRedissonClient")
    private final ObjectProvider<RedissonClient> redissonProvider;
    @Qualifier("jacksonObjectMapper")
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<Long, AgentSecurityPolicyVO> inMemoryFallback = new ConcurrentHashMap<>();

    @Override
    public AgentSecurityPolicyVO getPolicy(long tenantId) {
        verifyTenant(tenantId);
        RedissonClient client = redissonProvider.getIfAvailable();
        if (client != null) {
            try {
                RBucket<String> bucket = client.getBucket(POLICY_KEY_PREFIX + tenantId, StringCodec.INSTANCE);
                String raw = bucket.get();
                if (raw == null || raw.isBlank()) {
                    return AgentSecurityPolicyVO.defaults(true);
                }
                StoredPolicy stored = objectMapper.readValue(raw, StoredPolicy.class);
                return toVo(stored, true);
            } catch (Exception ex) {
                log.warn("Failed to read Agent security policy from Redis tenant={} reason={}",
                        tenantId, ex.getClass().getSimpleName());
            }
        }
        return inMemoryFallback.getOrDefault(tenantId, AgentSecurityPolicyVO.defaults(false));
    }

    @Override
    public AgentSecurityPolicyVO updatePolicy(
            long tenantId, long actorUserId, String actorUsername, AgentSecurityPolicyUpdateCmd cmd) {
        verifyTenant(tenantId);
        AgentSecurityPolicyVO current = getPolicy(tenantId);
        long nextVersion = current.policyVersion() + 1L;
        Instant now = Instant.now();
        String updatedBy = (actorUsername != null && !actorUsername.isBlank())
                ? actorUsername.trim()
                : String.valueOf(actorUserId);
        String semanticMode = normalizeMode(cmd.semanticMode());

        StoredPolicy stored = new StoredPolicy(
                cmd.enabled(),
                cmd.inputInjectionGuardEnabled(),
                cmd.blockOnHighRiskInjection(),
                cmd.semanticIntentGuardEnabled(),
                semanticMode,
                cmd.semanticBlockOnHighRisk(),
                cmd.semanticDowngradeMediumToReadOnly(),
                cmd.intentToolPruningEnabled(),
                clamp(cmd.semanticTimeoutMs(), 500, 15_000),
                cmd.indirectInjectionGuardEnabled(),
                cmd.blockIndirectInjectionOutput(),
                cmd.toolArgumentGuardEnabled(),
                cmd.blockSecretExfiltrationInTools(),
                cmd.outputSecretRedactionEnabled(),
                cmd.outputPiiRedactionEnabled(),
                cmd.killSwitchEnabled(),
                cleanList(cmd.killSwitchAgents(), 128),
                cleanList(cmd.blockedTools(), 128),
                cleanList(cmd.customBlockedPatterns(), 256),
                clamp(cmd.toolMaxRepeatedCalls(), 2, 50),
                clamp(cmd.toolMaxConsecutiveFailures(), 2, 50),
                nextVersion,
                updatedBy,
                now.toString());

        boolean synced = false;
        RedissonClient client = redissonProvider.getIfAvailable();
        if (client != null) {
            try {
                String json = objectMapper.writeValueAsString(stored);
                RBucket<String> bucket = client.getBucket(POLICY_KEY_PREFIX + tenantId, StringCodec.INSTANCE);
                bucket.set(json);
                synced = true;
            } catch (Exception ex) {
                log.warn("Failed to write Agent security policy to Redis tenant={} reason={}",
                        tenantId, ex.getClass().getSimpleName());
                throw new OrganizationApplicationException(
                        OrganizationFailureType.DEPENDENCY_UNAVAILABLE,
                        "AGENT_SECURITY_POLICY_SYNC_FAILED",
                        "failed to publish runtime security policy to Redis");
            }
        }
        AgentSecurityPolicyVO vo = toVo(stored, synced);
        inMemoryFallback.put(tenantId, vo);
        log.info("Agent security policy updated tenant={} version={} killSwitch={} semanticMode={} synced={}",
                tenantId, nextVersion, vo.killSwitchEnabled(), vo.semanticMode(), synced);
        return vo;
    }

    private static AgentSecurityPolicyVO toVo(StoredPolicy s, boolean redisSynced) {
        Instant parsedUpdatedAt = null;
        if (s.updatedAt() != null && !s.updatedAt().isBlank()) {
            try {
                parsedUpdatedAt = Instant.parse(s.updatedAt());
            } catch (Exception ignored) {
                parsedUpdatedAt = null;
            }
        }
        return new AgentSecurityPolicyVO(
                s.enabled(),
                s.inputInjectionGuardEnabled(),
                s.blockOnHighRiskInjection(),
                s.semanticIntentGuardEnabled(),
                normalizeMode(s.semanticMode()),
                s.semanticBlockOnHighRisk(),
                s.semanticDowngradeMediumToReadOnly(),
                s.intentToolPruningEnabled(),
                clamp(s.semanticTimeoutMs(), 500, 15_000),
                s.indirectInjectionGuardEnabled(),
                s.blockIndirectInjectionOutput(),
                s.toolArgumentGuardEnabled(),
                s.blockSecretExfiltrationInTools(),
                s.outputSecretRedactionEnabled(),
                s.outputPiiRedactionEnabled(),
                s.killSwitchEnabled(),
                cleanList(s.killSwitchAgents(), 128),
                cleanList(s.blockedTools(), 128),
                cleanList(s.customBlockedPatterns(), 256),
                clamp(s.toolMaxRepeatedCalls(), 2, 50),
                clamp(s.toolMaxConsecutiveFailures(), 2, 50),
                Math.max(0L, s.policyVersion()),
                s.updatedBy(),
                parsedUpdatedAt,
                redisSynced);
    }

    private static String normalizeMode(String raw) {
        if (raw == null || raw.isBlank()) {
            return "ADAPTIVE";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "OFF", "ADAPTIVE", "ALWAYS" -> upper;
            default -> "ADAPTIVE";
        };
    }

    private static List<String> cleanList(List<String> input, int maxLen) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        return input.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty() && s.length() <= maxLen)
                .distinct()
                .limit(64)
                .toList();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void verifyTenant(long tenantId) {
        if (tenantId <= 0 || !Objects.equals(EgonColaTenantIdProvider.currentTenantId(), tenantId)) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.FORBIDDEN,
                    "AGENT_SECURITY_POLICY_FORBIDDEN",
                    "security policy access denied");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record StoredPolicy(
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
            String updatedAt) {
    }
}
