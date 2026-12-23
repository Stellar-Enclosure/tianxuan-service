package top.egon.cola.platform.tianxuan.application.agent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import top.egon.cola.platform.tianxuan.application.agent.executor.command.AgentSecurityPolicyCmdExe;
import top.egon.cola.platform.tianxuan.application.agent.executor.query.AgentSecurityPolicyQueryExe;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyUpdateCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyVO;

@Slf4j
@Service("agentSecurityPolicyManage")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentSecurityPolicyManage {
    private final AgentSecurityPolicyQueryExe queryExe;
    private final AgentSecurityPolicyCmdExe cmdExe;

    public AgentSecurityPolicyVO getPolicy(long tenantId) {
        return queryExe.getPolicy(tenantId);
    }

    public AgentSecurityPolicyVO updatePolicy(
            long tenantId, long actorUserId, String actorUsername, AgentSecurityPolicyUpdateCmd cmd) {
        return cmdExe.updatePolicy(tenantId, actorUserId, actorUsername, cmd);
    }
}
