package top.egon.cola.platform.tianxuan.application.agent.executor.command;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyUpdateCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyVO;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentSecurityPolicyDomainService;

@Slf4j
@Component
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentSecurityPolicyCmdExe {
    private final AgentSecurityPolicyDomainService domain;

    public AgentSecurityPolicyVO updatePolicy(
            long tenantId, long actorUserId, String actorUsername, AgentSecurityPolicyUpdateCmd cmd) {
        return domain.updatePolicy(tenantId, actorUserId, actorUsername, cmd);
    }
}
