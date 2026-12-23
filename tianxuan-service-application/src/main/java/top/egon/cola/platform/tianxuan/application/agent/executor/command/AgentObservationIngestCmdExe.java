package top.egon.cola.platform.tianxuan.application.agent.executor.command;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentRunFeedbackCmd;
import top.egon.cola.platform.tianxuan.domain.agent.service.AgentObservationDomainService;

@Slf4j
@Component
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AgentObservationIngestCmdExe {
    private final AgentObservationDomainService domain;

    // Each event has one atomic INSERT. Its conflicting delivery is resolved using a fresh read,
    // so suspend any ambient transaction that PostgreSQL could otherwise abort on a uniqueness error.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void execute(long tenantId, AgentObservationEventVO event) {
        domain.ingest(tenantId, event);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void submitFeedback(long tenantId, long actorUserId, AgentObservationScopeVO scope,
            String runId, AgentRunFeedbackCmd cmd) {
        domain.submitFeedback(tenantId, actorUserId, scope, runId, cmd);
    }
}
