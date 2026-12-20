package top.egon.cola.platform.tianxuan.adapter.agent.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.component.yuheng.openapi.annotation.EgonApiCatalog;
import top.egon.cola.component.yuheng.openapi.annotation.EgonGatewayPolicy;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanCompiledScopeVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceType;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.RequiresPermissions;
import top.egon.cola.platform.tianxuan.application.agent.AgentObservationManage;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.agent.entities.*;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController("agentObservationController")
@RequestMapping("/api/v1/tianxuan/agent-observations")
@Tag(name="Tianxuan Agent Observations")
@EgonApiCatalog(businessDomainCode="xingyuan",businessDomainName="平台治理域",entityDomainCode="tianxuan",entityDomainName="天璇运行治理域",interfaceGroupCode="tianxuan")
@SecurityRequirement(name="nativeBearer")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@Validated
public class AgentObservationController {
    private static final String PAGE="tianxuan.page.agent-observations";
    private static final String CONTENT="tianxuan:agent:content";
    private final AgentObservationManage manage;

    @PostMapping("/events")
    @Operation(operationId="tianxuanAgentObservationIngestV1", summary="Persist a verified Agent observation event")
    @EgonGatewayPolicy(exposure=EgonGatewayPolicy.Exposure.INTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:ingest')")
    public ResponseEntity<Void> ingest(@Valid @RequestBody AgentObservationEventVO event) {
        var actor=TianquanDataScopeContext.currentActor();
        if(actor==null || !actor.serviceAccount() || !"service:tianji-agent-m2m".equals(actor.username()) || !authority("SCOPE_tianxuan:agent:ingest")) {throw denied();}
        // Tenant derives from the strict service credential filter, never from an unverified payload alone.
        if (!String.valueOf(actor.tenantId()).equals(event.tenantId())) {throw denied();}
        manage.ingest(actor.tenantId(),event);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @GetMapping("/runs")
    @Operation(operationId="tianxuanAgentObservationRunsV1",summary="List visible Agent runs")
    @EgonGatewayPolicy(exposure=EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key="tianxuan-service.api.agent-observations.runs.read",type=ResourceType.API,labelPage="tianxuan-service.permissions",labelKey="api.agent-observations.runs.read",oauthScopes="tianxuan:agent:read")
    @RequiresPermissions(codes="tianxuan:agent:read")
    public ResponseEntity<PageResultRecord<AgentObservationRunVO>> listRuns(@Valid @ModelAttribute AgentObservationQuery query) {
        var actor=readActor();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(manage.listRuns(actor.tenantId(),queryScope(actor),query));
    }

    @GetMapping("/summary")
    @Operation(operationId="tianxuanAgentObservationSummaryV1",summary="Summarize visible Agent runs")
    @EgonGatewayPolicy(exposure=EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key="tianxuan-service.api.agent-observations.summary.read",type=ResourceType.API,labelPage="tianxuan-service.permissions",labelKey="api.agent-observations.summary.read",oauthScopes="tianxuan:agent:read")
    @RequiresPermissions(codes="tianxuan:agent:read")
    public ResponseEntity<AgentObservationSummaryVO> summarize(@Valid @ModelAttribute AgentObservationQuery query) {
        var actor=readActor();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(manage.summarize(actor.tenantId(),queryScope(actor),query));
    }

    @GetMapping("/runs/{runId}")
    @Operation(operationId="tianxuanAgentObservationRunDetailV1",summary="Read visible run and child events")
    @EgonGatewayPolicy(exposure=EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan:agent:read')")
    @PermissionResource(key="tianxuan-service.api.agent-observations.detail.read",type=ResourceType.API,labelPage="tianxuan-service.permissions",labelKey="api.agent-observations.detail.read",oauthScopes="tianxuan:agent:read")
    @RequiresPermissions(codes="tianxuan:agent:read")
    public ResponseEntity<AgentObservationDetailVO> detail(@PathVariable @NotBlank @Size(max=128) String runId,
            @RequestParam(defaultValue="false") boolean includeContent) {
        var actor=readActor();
        var contentScope=includeContent ? contentScope(actor) : AgentObservationScopeVO.none();
        var detail=manage.detail(actor.tenantId(),queryScope(actor),contentScope,runId);
        if(includeContent) {
            log.info("Agent observation content read tenant={} user={} run={} included={}",actor.tenantId(),actor.userId(),runId.replaceAll("[\\p{Cntrl}]","?"),detail.contentIncluded());
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(detail);
    }

    private static TianquanMeDataScopeVO readActor() {
        var actor=TianquanDataScopeContext.currentActor();
        if(actor==null || actor.serviceAccount() || actor.tenantId()<=0 || actor.userId()==null || actor.userId()<=0 || !authority("SCOPE_tianxuan:agent:read")) {throw denied();}
        if(!actor.superAdmin() && (!actor.subscribedApps().contains("tianxuan") || (!actor.pageCodes().contains(PAGE) && !actor.menuScopes().containsKey(PAGE)))) {throw denied();}
        return actor;
    }
    private static AgentObservationScopeVO queryScope(TianquanMeDataScopeVO actor) {
        var scope=toScope(actor,actor.resolveMenuScope(PAGE));
        if(!scope.permitsAnything()){throw denied();}
        return scope;
    }
    private static AgentObservationScopeVO contentScope(TianquanMeDataScopeVO actor) {
        if(!actor.superAdmin() && !actor.actionCodes().contains(CONTENT) && !actor.actionScopes().containsKey(CONTENT)) {return AgentObservationScopeVO.none();}
        return toScope(actor,actor.resolveActionScope(CONTENT,new String[0],PAGE));
    }
    private static AgentObservationScopeVO toScope(TianquanMeDataScopeVO actor,TianquanCompiledScopeVO scope) {
        if(scope==null || scope.deny()){return AgentObservationScopeVO.none();}
        if(scope.all()){return AgentObservationScopeVO.unrestricted();}
        // Original producer-supplied subject ID, never the M2M insert audit actor.
        return new AgentObservationScopeVO(false,List.of(String.valueOf(actor.userId())),scope.selfOnly()?List.of():scope.orgIds(),scope.selfOnly()?List.of():scope.deptIds());
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String,String>> invalidObservationBody() {
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(Map.of("code","AGENT_OBSERVATION_INVALID","message","invalid observation JSON"));
    }
    private static boolean authority(String value) {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        return authentication!=null && authentication.isAuthenticated() && authentication.getAuthorities().stream().anyMatch(a->value.equals(a.getAuthority()));
    }
    private static OrganizationApplicationException denied(){return new OrganizationApplicationException(OrganizationFailureType.FORBIDDEN,"AGENT_OBSERVATION_FORBIDDEN","observation access denied");}
}
