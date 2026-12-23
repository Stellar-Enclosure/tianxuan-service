package top.egon.cola.platform.tianxuan.domain.agent.service;

import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyUpdateCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyVO;

public interface AgentSecurityPolicyDomainService {
    AgentSecurityPolicyVO getPolicy(long tenantId);

    AgentSecurityPolicyVO updatePolicy(
            long tenantId, long actorUserId, String actorUsername, AgentSecurityPolicyUpdateCmd cmd);
}
