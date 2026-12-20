package top.egon.cola.platform.tianxuan.domain.agent.entities;

import java.util.List;

/** Immutable snapshot of trusted owner visibility; scope-only IDs never come from query parameters. */
public record AgentObservationScopeVO(boolean all, List<String> userIds, List<Long> orgIds, List<Long> deptIds) {
    public AgentObservationScopeVO {
        userIds = List.copyOf(userIds);
        orgIds = List.copyOf(orgIds);
        deptIds = List.copyOf(deptIds);
    }
    public static AgentObservationScopeVO none() {
        return new AgentObservationScopeVO(false, List.of(), List.of(), List.of());
    }
    public static AgentObservationScopeVO unrestricted() {
        return new AgentObservationScopeVO(true, List.of(), List.of(), List.of());
    }
    public boolean matches(String userId, Long orgId, Long deptId) {
        return all || userIds.contains(userId) || (orgId != null && orgIds.contains(orgId))
                || (deptId != null && deptIds.contains(deptId));
    }
    public boolean permitsAnything() {
        return all || !userIds.isEmpty() || !orgIds.isEmpty() || !deptIds.isEmpty();
    }
}
