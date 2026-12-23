package top.egon.cola.platform.tianxuan.adapter.agent.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionDefinition;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionMessage;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.RequiresPermissions;
import top.egon.cola.platform.tianquan.jianshen.starter.security.RBACAPIResource;
import top.egon.cola.platform.tianxuan.application.agent.AgentObservationManage;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationDetailVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationEventVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationRunVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationSummaryVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentRunFeedbackCmd;

@Slf4j
@RestController("agentObservationController")
@RequestMapping("/api/v1/tianxuan/agent-observations")
@Tag(name = "Tianxuan Agent Observations")
@EgonApiCatalog(businessDomainCode = "xingyuan", businessDomainName = "平台治理域", entityDomainCode = "tianxuan",
        entityDomainName = "天璇动态线程池与集群治理域", interfaceGroupCode = "tianxuan")
@SecurityRequirement(name = "nativeBearer")
@PermissionDefinition(code = AgentObservationController.INGEST, meaning = "Receive trusted Agent observations",
        labelPage = AgentObservationController.LABEL_PAGE, labelKey = "permission.agent-observations.ingest")
@PermissionDefinition(code = AgentObservationController.READ, meaning = "Read visible tenant Agent observations",
        labelPage = AgentObservationController.LABEL_PAGE, labelKey = "permission.agent-observations.read")
@PermissionDefinition(code = AgentObservationController.CONTENT,
        meaning = "Read visible Agent request and execution content", labelPage = AgentObservationController.LABEL_PAGE,
        labelKey = "permission.agent-observations.content")
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "permission.agent-observations.ingest",
        defaultLocale = "en-US",
        defaults =
        {
            @LocalizedText(locale = "en-US", text = "Receive Agent observations")
            , @LocalizedText(locale = "zh-CN", text = "接收 Agent 观测事件")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "permission.agent-observations.read",
        defaultLocale = "en-US",
        defaults =
        {
            @LocalizedText(locale = "en-US", text = "Read Agent observations")
            , @LocalizedText(locale = "zh-CN", text = "查看 Agent 观测记录")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "permission.agent-observations.content",
        defaultLocale = "en-US",
        defaults =
        {
            @LocalizedText(locale = "en-US", text = "Read Agent observation content")
            , @LocalizedText(locale = "zh-CN", text = "查看 Agent 观测正文")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-observations.ingest",
        defaultLocale = "en-US",
        defaults =
        {
            @LocalizedText(locale = "en-US", text = "Receive Agent event")
            , @LocalizedText(locale = "zh-CN", text = "接收 Agent 事件")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-observations.runs.read",
        defaultLocale = "en-US",
        defaults =
        {
            @LocalizedText(locale = "en-US", text = "List Agent runs")
            , @LocalizedText(locale = "zh-CN", text = "查询 Agent 运行记录")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-observations.summary.read",
        defaultLocale = "en-US",
        defaults =
        {
            @LocalizedText(locale = "en-US", text = "Summarize Agent runs")
            , @LocalizedText(locale = "zh-CN", text = "汇总 Agent 运行统计")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-observations.detail.read",
        defaultLocale = "en-US",
        defaults =
        {
            @LocalizedText(locale = "en-US", text = "Read Agent run details")
            , @LocalizedText(locale = "zh-CN", text = "查询 Agent 运行详情")
        })
@PermissionMessage(pageCode = AgentObservationController.LABEL_PAGE, key = "api.agent-observations.feedback.write",
        defaultLocale = "en-US",
        defaults =
        {
            @LocalizedText(locale = "en-US", text = "Submit Agent run feedback")
            , @LocalizedText(locale = "zh-CN", text = "提交 Agent 运行反馈")
        })
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@Validated
public class AgentObservationController {
    static final String LABEL_PAGE = "tianxuan-service.permissions";
    static final String INGEST = "tianxuan:agent:ingest";
    static final String READ = "tianxuan:agent:read";
    static final String CONTENT = "tianxuan:agent:content";

    private static final String PAGE = "tianxuan.page.agent-observations";
    private static final String TRUSTED_PRODUCER = "service:tianji-agent-m2m";
    private final AgentObservationManage manage;

    @PostMapping("/events")
    @Operation(operationId = "tianxuanAgentObservationIngestV1", summary = "Persist a verified Agent observation event")
    @ApiResponse(responseCode = "204", description = "Event accepted or identical delivery already accepted")
    @ApiResponse(responseCode = "409", description = "Event identity conflicts with previously accepted content")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.INTERNAL, idempotency = EgonGatewayPolicy.Idempotency.TRUE)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:ingest')")
    @PermissionResource(key = "tianxuan-service.api.agent-observations.ingest", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-observations.ingest",
            allowedPrincipals = PermissionManifest.PrincipalType.SERVICE, oauthScopes = INGEST)
    @RequiresPermissions(codes = INGEST)
    @RBACAPIResource(
            code = "tianxuan-service.api.agent-observations.ingest", permission = INGEST, name = "Receive Agent event")
    public ResponseEntity<Void>
    ingest(@Valid @RequestBody AgentObservationEventVO event) {
        var actor = TianquanDataScopeContext.currentActor();
        if (actor == null || !actor.serviceAccount() || !TRUSTED_PRODUCER.equals(actor.username())
                || !authority("SCOPE_" + INGEST)) {
            throw denied();
        }
        // Tenant derives from the strict service-credential filter and must match the event tenant.
        if (!String.valueOf(actor.tenantId()).equals(event.tenantId())) {
            throw denied();
        }
        manage.ingest(actor.tenantId(), event);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @GetMapping("/runs")
    @Operation(operationId = "tianxuanAgentObservationRunsV1", summary = "List visible Agent runs")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-observations.runs.read", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-observations.runs.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(
            code = "tianxuan-service.api.agent-observations.runs.read", permission = READ, name = "List Agent runs")
    public ResponseEntity<PageResultRecord<AgentObservationRunVO>> listRuns(
            @Valid @ParameterObject @ModelAttribute AgentObservationQuery query) {
        var actor = readActor();
        try {
            var result = manage.listRuns(actor.tenantId(), queryScope(actor), query);
            log.info("Agent observation metadata read tenant={} user={} action=list count={} page={} pageSize={}",
                    actor.tenantId(), actor.userId(), result.records().size(), query.getPageNo(), query.getPageSize());
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
        } catch (RuntimeException failure) {
            auditReadFailure(actor, "list", null, false, failure);
            throw failure;
        }
    }

    @GetMapping("/summary")
    @Operation(operationId = "tianxuanAgentObservationSummaryV1", summary = "Summarize visible Agent runs")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-observations.summary.read", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-observations.summary.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-observations.summary.read", permission = READ,
            name = "Summarize Agent runs")
    public ResponseEntity<AgentObservationSummaryVO> summarize(
            @Valid @ParameterObject @ModelAttribute AgentObservationQuery query) {
        var actor = readActor();
        try {
            var summary = manage.summarize(actor.tenantId(), queryScope(actor), query);
            log.info("Agent observation metadata read tenant={} user={} action=summary totalRuns={}", actor.tenantId(),
                    actor.userId(), summary.totalRuns());
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(summary);
        } catch (RuntimeException failure) {
            auditReadFailure(actor, "summary", null, false, failure);
            throw failure;
        }
    }

    @GetMapping("/runs/{runId}")
    @Operation(operationId = "tianxuanAgentObservationRunDetailV1", summary = "Read visible run and child events")
    @ApiResponse(responseCode = "200", description = "Visible run details and permission-scoped events")
    @ApiResponse(responseCode = "404", description = "Run not found or outside the visible data scope")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-observations.detail.read", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-observations.detail.read",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-observations.detail.read", permission = READ,
            name = "Read Agent run details")
    public ResponseEntity<AgentObservationDetailVO>
    detail(@PathVariable @NotBlank @Size(max = 128) String runId,
            @RequestParam(defaultValue = "false") boolean includeContent) {
        var actor = readActor();
        try {
            var contentScope = includeContent ? contentScope(actor) : AgentObservationScopeVO.none();
            var detail = manage.detail(actor.tenantId(), queryScope(actor), contentScope, runId);
            log.info("Agent observation metadata read tenant={} user={} action=detail run={} count={}",
                    actor.tenantId(), actor.userId(), auditIdentifier(runId), detail.events().size());
            if (includeContent) {
                log.info("Agent observation content read tenant={} user={} run={} included={} truncated={}",
                        actor.tenantId(), actor.userId(), auditIdentifier(runId), detail.contentIncluded(),
                        detail.truncated());
            }
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(detail);
        } catch (RuntimeException failure) {
            auditReadFailure(actor, "detail", runId, includeContent, failure);
            throw failure;
        }
    }

    @PostMapping("/runs/{runId}/feedback")
    @Operation(operationId = "tianxuanAgentObservationFeedbackV1", summary = "Submit quality feedback on a visible Agent run")
    @ApiResponse(responseCode = "204", description = "Feedback accepted")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL, idempotency = EgonGatewayPolicy.Idempotency.TRUE)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key = "tianxuan-service.api.agent-observations.feedback.write", type = ResourceType.API,
            labelPage = LABEL_PAGE, labelKey = "api.agent-observations.feedback.write",
            allowedPrincipals = PermissionManifest.PrincipalType.USER, oauthScopes = READ)
    @RequiresPermissions(codes = READ)
    @RBACAPIResource(code = "tianxuan-service.api.agent-observations.feedback.write", permission = READ,
            name = "Submit Agent run feedback")
    public ResponseEntity<Void> submitFeedback(
            @PathVariable @NotBlank @Size(max = 128) String runId,
            @Valid @RequestBody AgentRunFeedbackCmd cmd) {
        var actor = readActor();
        manage.submitFeedback(actor.tenantId(), actor.userId(), queryScope(actor), runId, cmd);
        log.info("Agent observation feedback recorded tenant={} user={} run={} rating={}",
                actor.tenantId(), actor.userId(), auditIdentifier(runId), cmd.rating());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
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
        // Use the observed subject identity for business row ownership; the persistence audit actor remains the
        // producer.
        return new AgentObservationScopeVO(false, List.of(String.valueOf(actor.userId())),
                scope.selfOnly() ? List.of() : scope.orgIds(), scope.selfOnly() ? List.of() : scope.deptIds());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> invalidObservationBody() {
        return ResponseEntity.badRequest()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("code", "AGENT_OBSERVATION_INVALID", "message", "invalid observation JSON"));
    }

    private static void auditReadFailure(TianquanMeDataScopeVO actor, String action, String runId,
            boolean contentRequested, RuntimeException failure) {
        log.info(
                "Agent observation read unsuccessful tenant={} user={} action={} run={} contentRequested={} reasonType={}",
                actor.tenantId(), actor.userId(), action, auditIdentifier(runId), contentRequested,
                failure.getClass().getSimpleName());
    }

    private static String auditIdentifier(String runId) {
        return runId == null ? "" : runId.replaceAll("[\\p{Cntrl}]", "?");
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
