package top.egon.cola.platform.tianxuan.adapter.agent.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.component.yuheng.openapi.annotation.EgonApiCatalog;
import top.egon.cola.component.yuheng.openapi.annotation.EgonGatewayPolicy;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanCompiledScopeVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.PermissionManifest;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceType;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.LocalizedText;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionMessage;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.RequiresPermissions;
import top.egon.cola.platform.tianquan.jianshen.starter.security.RBACAPIResource;
import top.egon.cola.platform.tianxuan.application.agent.AgentObservationManage;
import top.egon.cola.platform.tianxuan.application.agent.AgentSecurityPolicyManage;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyUpdateCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPolicyVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentSecurityPostureVO;

@Slf4j
@RestController("agentSecurityGovernanceController")
@RequestMapping("/api/v1/tianxuan/agent-observations")
@Tag(name = "Tianxuan Agent Security & Posture")
@EgonApiCatalog(businessDomainCode = "xingyuan", businessDomainName = "平台治理域", entityDomainCode = "tianxuan",
        entityDomainName = "天璇动态线程池与集群治理域", interfaceGroupCode = "tianxuan")
@SecurityRequirement(name = "nativeBearer")
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-observations.posture.read",
        defaultLocale = "en-US",
        defaults = {
            @LocalizedText(locale = "en-US", text = "Read Agent security posture"),
            @LocalizedText(locale = "zh-CN", text = "查看 Agent 实时安全态势")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-observations.policy.read",
        defaultLocale = "en-US",
        defaults = {
            @LocalizedText(locale = "en-US", text = "Read Agent security policy"),
            @LocalizedText(locale = "zh-CN", text = "查看 Agent 运行时防护策略")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-observations.policy.write",
        defaultLocale = "en-US",
        defaults = {
            @LocalizedText(locale = "en-US", text = "Update Agent security policy"),
            @LocalizedText(locale = "zh-CN", text = "更新 Agent 运行时防护策略")
        })
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@Validated
public class AgentSecurityGovernanceController {
    private static final String PAGE = "tianxuan.page.agent-observations";
    private static final String READ = AgentObservationController.READ;
    private static final String LABEL_PAGE = AgentObservationController.LABEL_PAGE;

    private final AgentObservationManage observationManage;
    private final AgentSecurityPolicyManage policyManage;

    @GetMapping("/posture")
    @Operation(operationId = "tianxuanAgentSecurityPostureV1",
            summary = "Get real-time Agent security posture trends, intent distribution, recent alerts, and active anomalies")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-observations.posture.read", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-observations.posture.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-observations.posture.read", permission = READ,
            name = "Read Agent security posture")
    public ResponseEntity<AgentSecurityPostureVO> posture(
            @RequestParam(defaultValue = "24") @Min(1) @Max(168) int windowHours,
            @RequestParam(required = false) @Size(max = 128) String agentKey) {
        var actor = readActor();
        var scope = queryScope(actor);
        var result = observationManage.posture(actor.tenantId(), scope, windowHours, agentKey);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    @GetMapping("/security-policy")
    @Operation(operationId = "tianxuanAgentSecurityPolicyReadV1",
            summary = "Read live runtime Agent security & intent-guard policy")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-observations.policy.read", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-observations.policy.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-observations.policy.read", permission = READ,
            name = "Read Agent security policy")
    public ResponseEntity<AgentSecurityPolicyVO> getPolicy() {
        var actor = readActor();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(policyManage.getPolicy(actor.tenantId()));
    }

    @PutMapping("/security-policy")
    @Operation(operationId = "tianxuanAgentSecurityPolicyUpdateV1",
            summary = "Update live runtime Agent security & intent-guard policy synchronized via Redis")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL, idempotency = EgonGatewayPolicy.Idempotency.TRUE)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-observations.policy.write", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-observations.policy.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-observations.policy.write", permission = READ,
            name = "Update Agent security policy")
    public ResponseEntity<AgentSecurityPolicyVO> updatePolicy(@Valid @RequestBody AgentSecurityPolicyUpdateCmd cmd) {
        var actor = readActor();
        var scope = queryScope(actor);
        if (!actor.superAdmin() && !scope.all()) {
            throw denied();
        }
        var updated = policyManage.updatePolicy(actor.tenantId(), actor.userId(), actor.username(), cmd);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(updated);
    }

    private static TianquanMeDataScopeVO readActor() {
        var actor = TianquanDataScopeContext.currentActor();
        if (actor == null || actor.serviceAccount() || actor.tenantId() <= 0 || actor.userId() == null
                || actor.userId() <= 0 || !authority("SCOPE_" + READ)) {
            throw denied();
        }
        if (!actor.superAdmin()
                && (!actor.subscribedApps().contains("tianxuan")
                        || (!actor.pageCodes().contains(PAGE) && !actor.menuScopes().containsKey(PAGE)))) {
            throw denied();
        }
        return actor;
    }

    private static AgentObservationScopeVO queryScope(TianquanMeDataScopeVO actor) {
        var scope = toScope(actor, actor.resolveMenuScope(PAGE));
        if (!scope.permitsAnything()) {
            throw denied();
        }
        return scope;
    }

    private static AgentObservationScopeVO toScope(TianquanMeDataScopeVO actor, TianquanCompiledScopeVO scope) {
        if (scope == null || scope.deny()) {
            return AgentObservationScopeVO.none();
        }
        if (scope.all()) {
            return AgentObservationScopeVO.unrestricted();
        }
        return new AgentObservationScopeVO(false, List.of(String.valueOf(actor.userId())),
                scope.selfOnly() ? List.of() : scope.orgIds(), scope.selfOnly() ? List.of() : scope.deptIds());
    }

    private static boolean authority(String value) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(a -> value.equals(a.getAuthority()));
    }

    private static OrganizationApplicationException denied() {
        return new OrganizationApplicationException(
                OrganizationFailureType.FORBIDDEN, "AGENT_OBSERVATION_FORBIDDEN", "observation access denied");
    }
}
