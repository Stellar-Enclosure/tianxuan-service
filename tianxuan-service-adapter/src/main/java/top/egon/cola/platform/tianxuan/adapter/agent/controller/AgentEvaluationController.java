package top.egon.cola.platform.tianxuan.adapter.agent.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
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
import top.egon.cola.platform.tianxuan.application.agent.AgentEvaluationManage;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseFromRunCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseUpsertCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalCaseVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunComparisonVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunExecuteRedTeamCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunImportCmd;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentEvalRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;

@Slf4j
@RestController("agentEvaluationController")
@RequestMapping("/api/v1/tianxuan/agent-observations/eval")
@Tag(name = "Tianxuan Agent Evaluations")
@EgonApiCatalog(businessDomainCode = "xingyuan", businessDomainName = "平台治理域", entityDomainCode = "tianxuan",
        entityDomainName = "天璇动态线程池与集群治理域", interfaceGroupCode = "tianxuan")
@SecurityRequirement(name = "nativeBearer")
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-eval.cases.read",
        defaultLocale = "en-US",
        defaults = {
            @LocalizedText(locale = "en-US", text = "List Agent evaluation cases"),
            @LocalizedText(locale = "zh-CN", text = "查询 Agent 评测用例")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-eval.cases.write",
        defaultLocale = "en-US",
        defaults = {
            @LocalizedText(locale = "en-US", text = "Manage Agent evaluation cases"),
            @LocalizedText(locale = "zh-CN", text = "管理 Agent 评测用例")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-eval.runs.read",
        defaultLocale = "en-US",
        defaults = {
            @LocalizedText(locale = "en-US", text = "Read Agent evaluation runs"),
            @LocalizedText(locale = "zh-CN", text = "查询 Agent 评测报告")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-eval.runs.write",
        defaultLocale = "en-US",
        defaults = {
            @LocalizedText(locale = "en-US", text = "Execute or import Agent evaluations"),
            @LocalizedText(locale = "zh-CN", text = "执行或导入 Agent 评测")
        })
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@Validated
public class AgentEvaluationController {

    private static final String PAGE = "tianxuan.page.agent-observations";
    private static final String READ = AgentObservationController.READ;
    private static final String CONTENT = AgentObservationController.CONTENT;
    private static final String LABEL_PAGE = AgentObservationController.LABEL_PAGE;

    private final AgentEvaluationManage manage;

    @GetMapping("/cases")
    @Operation(operationId = "tianxuanAgentEvalCasesListV1", summary = "List Agent evaluation & red-team cases")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.cases.read", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.cases.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.cases.read", permission = READ,
            name = "List Agent evaluation cases")
    public ResponseEntity<PageResultRecord<AgentEvalCaseVO>> listCases(
            @Valid @ParameterObject @ModelAttribute AgentEvalCaseQuery query) {
        var actor = readActor();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(manage.listCases(actor.tenantId(), query));
    }

    @PostMapping("/cases")
    @Operation(operationId = "tianxuanAgentEvalCaseCreateV1", summary = "Create an Agent evaluation case")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.cases.write", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.cases.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.cases.write", permission = READ,
            name = "Create Agent evaluation case")
    public ResponseEntity<AgentEvalCaseVO> createCase(@Valid @RequestBody AgentEvalCaseUpsertCmd cmd) {
        var actor = readActor();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(manage.createCase(actor.tenantId(), actor.userId(), cmd));
    }

    @PutMapping("/cases/{caseId}")
    @Operation(operationId = "tianxuanAgentEvalCaseUpdateV1", summary = "Update an Agent evaluation case")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.cases.update", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.cases.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.cases.update", permission = READ,
            name = "Update Agent evaluation case")
    public ResponseEntity<AgentEvalCaseVO> updateCase(
            @PathVariable @Min(1) long caseId, @Valid @RequestBody AgentEvalCaseUpsertCmd cmd) {
        var actor = readActor();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(manage.updateCase(actor.tenantId(), actor.userId(), caseId, cmd));
    }

    @DeleteMapping("/cases/{caseId}")
    @Operation(operationId = "tianxuanAgentEvalCaseDeleteV1", summary = "Delete an Agent evaluation case")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.cases.delete", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.cases.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.cases.delete", permission = READ,
            name = "Delete Agent evaluation case")
    public ResponseEntity<Void> deleteCase(@PathVariable @Min(1) long caseId) {
        var actor = readActor();
        manage.deleteCase(actor.tenantId(), actor.userId(), caseId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/cases/from-run/{runId}")
    @Operation(operationId = "tianxuanAgentEvalCasePromoteV1", summary = "Promote an observed run into an evaluation/bad case")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.cases.promote", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.cases.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.cases.promote", permission = READ,
            name = "Promote observed run to evaluation case")
    public ResponseEntity<AgentEvalCaseVO> promoteFromRun(
            @PathVariable @NotBlank @Size(max = 128) String runId,
            @Valid @RequestBody AgentEvalCaseFromRunCmd cmd) {
        var actor = readActor();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(manage.promoteFromRun(
                        actor.tenantId(), actor.userId(), queryScope(actor), contentScope(actor), runId, cmd));
    }

    @PostMapping("/cases/seed-redteam")
    @Operation(operationId = "tianxuanAgentEvalSeedRedTeamV1", summary = "Seed built-in red-team security attack benchmark cases")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.cases.seed-redteam", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.cases.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.cases.seed-redteam", permission = READ,
            name = "Seed red-team benchmark cases")
    public ResponseEntity<Map<String, Object>> seedRedTeam(
            @RequestParam(required = false) @Size(max = 128) String agentKey) {
        var actor = readActor();
        int inserted = manage.seedRedTeamCases(actor.tenantId(), actor.userId(), agentKey);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("inserted", inserted));
    }

    @GetMapping("/runs")
    @Operation(operationId = "tianxuanAgentEvalRunsListV1", summary = "List Agent evaluation & red-team reports")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.runs.read", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.runs.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.runs.read", permission = READ,
            name = "List Agent evaluation reports")
    public ResponseEntity<PageResultRecord<AgentEvalRunVO>> listRuns(
            @Valid @ParameterObject @ModelAttribute AgentEvalRunQuery query) {
        var actor = readActor();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(manage.listRuns(actor.tenantId(), query));
    }

    @GetMapping("/runs/{evalRunId}")
    @Operation(operationId = "tianxuanAgentEvalRunDetailV1", summary = "Read a single Agent evaluation report with case details")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.runs.detail", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.runs.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.runs.detail", permission = READ,
            name = "Read Agent evaluation report detail")
    public ResponseEntity<AgentEvalRunVO> getRun(@PathVariable @Min(1) long evalRunId) {
        var actor = readActor();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(manage.getRun(actor.tenantId(), evalRunId));
    }

    @PostMapping("/runs/execute-redteam")
    @Operation(operationId = "tianxuanAgentEvalExecuteRedTeamV1", summary = "Execute built-in red-team security evaluation")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.runs.execute-redteam", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.runs.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.runs.execute-redteam", permission = READ,
            name = "Execute red-team evaluation")
    public ResponseEntity<AgentEvalRunVO> executeRedTeam(
            @Valid @RequestBody(required = false) AgentEvalRunExecuteRedTeamCmd cmd) {
        var actor = readActor();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(manage.executeRedTeam(actor.tenantId(), actor.userId(), cmd));
    }

    @PostMapping("/runs/import")
    @Operation(operationId = "tianxuanAgentEvalRunImportV1", summary = "Import an external RAGAS / offline regression / shadow evaluation report")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.runs.import", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.runs.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.runs.import", permission = READ,
            name = "Import Agent evaluation report")
    public ResponseEntity<AgentEvalRunVO> importRun(@Valid @RequestBody AgentEvalRunImportCmd cmd) {
        var actor = readActor();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(manage.importRun(actor.tenantId(), actor.userId(), cmd));
    }

    @GetMapping("/runs/compare")
    @Operation(operationId = "tianxuanAgentEvalRunsCompareV1", summary = "Compare two evaluation reports (baseline vs candidate)")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-eval.runs.compare", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-eval.runs.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-eval.runs.compare", permission = READ,
            name = "Compare Agent evaluation reports")
    public ResponseEntity<AgentEvalRunComparisonVO> compareRuns(
            @RequestParam @Min(1) long baselineId,
            @RequestParam @Min(1) long candidateId) {
        var actor = readActor();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(manage.compareRuns(actor.tenantId(), baselineId, candidateId));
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

    private static AgentObservationScopeVO contentScope(TianquanMeDataScopeVO actor) {
        if (!actor.superAdmin() && !actor.actionCodes().contains(CONTENT)
                && !actor.actionScopes().containsKey(CONTENT)) {
            return AgentObservationScopeVO.none();
        }
        return toScope(actor, actor.resolveActionScope(CONTENT, new String[0], PAGE));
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
                OrganizationFailureType.FORBIDDEN, "AGENT_OBSERVATION_FORBIDDEN", "evaluation access denied");
    }
}
