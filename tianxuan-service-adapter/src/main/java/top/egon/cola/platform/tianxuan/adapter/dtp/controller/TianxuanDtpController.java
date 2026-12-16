package top.egon.cola.platform.tianxuan.adapter.dtp.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.component.yuheng.openapi.annotation.EgonApiCatalog;
import top.egon.cola.component.yuheng.openapi.annotation.EgonGatewayPolicy;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScope;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.ResourceType;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.PermissionResource;
import top.egon.cola.platform.tianquan.jianshen.contract.permission.annotation.RequiresPermissions;
import top.egon.cola.platform.tianquan.jianshen.starter.security.RBACAPIResource;
import top.egon.cola.platform.tianxuan.adapter.dtp.pojo.dto.ResizeDtpExecutorDTO;
import top.egon.cola.platform.tianxuan.adapter.dtp.pojo.dto.UpdateDtpVirtualLimitDTO;
import top.egon.cola.platform.tianxuan.application.dtp.manage.DtpObservabilityManage;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.command.ResizeDtpExecutorCommand;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.command.UpdateDtpVirtualLimitCommand;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.query.DtpAuditQuery;
import top.egon.cola.platform.tianxuan.application.dtp.pojo.query.DtpMetricsQuery;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpAuditRecord;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpExecutorSnapshot;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpMetricSeries;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpOverviewReport;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpPublishOutcome;
import top.egon.cola.platform.tianxuan.domain.dtp.service.DtpGovernanceDomainService;

import java.util.List;
import java.util.Set;

/**
 * Tianxuan Cloud Operations & Observability REST endpoints for Dynamic Thread Pool (DTP) governance.
 */
@RestController("tianxuanDtpController")
@RequestMapping("/api/v1/tianxuan/dtp")
@Tag(name = "tianxuan")
@EgonApiCatalog(
        businessDomainCode = "xingyuan",
        businessDomainName = "平台治理域",
        entityDomainCode = "tianxuan",
        entityDomainName = "天璇动态线程池与集群治理域",
        interfaceGroupCode = "tianxuan")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@SecurityRequirement(name = "nativeBearer")
@TianquanDataScope(menu = "tianxuan.page.dtp.executors", fallbackMenus = {"tianxuan.page.dashboard"})
public class TianxuanDtpController {

    @Qualifier("dtpObservabilityManage")
    private final DtpObservabilityManage manage;

    @GetMapping("/overview")
    @Operation(operationId = "tianxuanDtpOverviewV1", summary = "Get aggregated DTP overview report across all apps and executors", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:read')")
    @PermissionResource(key = "tianxuan-service.api.dtp.overview.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.overview.read", oauthScopes = {"tianxuan-service:dtp:read"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:read"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.overview.read", permission = "tianxuan-service:dtp:read", name = "Get DTP Overview Report")
    public DtpOverviewReport getOverview() {
        return manage.getOverviewReport();
    }

    @GetMapping("/apps")
    @Operation(operationId = "tianxuanDtpListAppsV1", summary = "List registered DTP applications", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:read')")
    @PermissionResource(key = "tianxuan-service.api.dtp.apps.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.apps.read", oauthScopes = {"tianxuan-service:dtp:read"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:read"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.apps.read", permission = "tianxuan-service:dtp:read", name = "List DTP Apps")
    public Set<String> listApps() {
        return manage.listApps();
    }

    @GetMapping("/apps/{appName}/instances")
    @Operation(operationId = "tianxuanDtpListInstancesV1", summary = "List registered instances for an application", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:read')")
    @PermissionResource(key = "tianxuan-service.api.dtp.instances.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.instances.read", oauthScopes = {"tianxuan-service:dtp:read"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:read"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.instances.read", permission = "tianxuan-service:dtp:read", name = "List DTP Instances")
    public Set<String> listInstances(@PathVariable String appName) {
        return manage.listInstances(appName);
    }

    @GetMapping("/apps/{appName}/instances/{instanceId}/executors")
    @Operation(operationId = "tianxuanDtpListExecutorsV1", summary = "List live executor snapshots for an instance", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:read')")
    @PermissionResource(key = "tianxuan-service.api.dtp.executors.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.executors.read", oauthScopes = {"tianxuan-service:dtp:read"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:read"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.executors.read", permission = "tianxuan-service:dtp:read", name = "List DTP Executors")
    public List<DtpExecutorSnapshot> listExecutors(@PathVariable String appName, @PathVariable String instanceId) {
        return manage.listExecutors(appName, instanceId);
    }

    @GetMapping("/apps/{appName}/instances/{instanceId}/executors/{executorName}")
    @Operation(operationId = "tianxuanDtpGetExecutorV1", summary = "Get a single live executor snapshot", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:read')")
    @PermissionResource(key = "tianxuan-service.api.dtp.executor.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.executor.read", oauthScopes = {"tianxuan-service:dtp:read"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:read"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.executor.read", permission = "tianxuan-service:dtp:read", name = "Get DTP Executor")
    public ResponseEntity<DtpExecutorSnapshot> getExecutor(@PathVariable String appName,
                                                           @PathVariable String instanceId,
                                                           @PathVariable String executorName) {
        return manage.getExecutor(appName, instanceId, executorName)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/apps/{appName}/executors/{executorName}/metrics")
    @Operation(operationId = "tianxuanDtpQueryMetricsV1", summary = "Query historical DTP metrics from Prometheus/Mimir", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:read')")
    @PermissionResource(key = "tianxuan-service.api.dtp.metrics.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.metrics.read", oauthScopes = {"tianxuan-service:dtp:read"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:read"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.metrics.read", permission = "tianxuan-service:dtp:read", name = "Query DTP Metrics")
    public List<DtpMetricSeries> queryMetrics(@PathVariable String appName,
                                              @PathVariable String executorName,
                                              @RequestParam(required = false) String instanceId,
                                              @RequestParam(required = false) String range,
                                              @RequestParam(required = false) String step) {
        return manage.queryMetrics(DtpMetricsQuery.builder()
                .appName(appName)
                .instanceId(instanceId)
                .executorName(executorName)
                .range(range)
                .step(step)
                .build());
    }

    @PostMapping("/apps/{appName}/instances/{instanceId}/executors/{executorName}/resize")
    @Operation(operationId = "tianxuanDtpResizeExecutorV1", summary = "Resize a single instance platform or Spring executor", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:resize')")
    @PermissionResource(key = "tianxuan-service.api.dtp.executors.resize", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.executors.resize", oauthScopes = {"tianxuan-service:dtp:resize"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:resize"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.executors.resize", permission = "tianxuan-service:dtp:resize", name = "Resize DTP Executor")
    @TianquanDataScope(
            menu = "tianxuan.page.dtp.executors",
            fallbackMenus = {"tianxuan.page.dashboard"},
            action = "tianxuan:dtp:tune",
            mode = TianquanDataScope.Mode.WRITE
    )
    public DtpPublishOutcome resizeExecutor(@PathVariable String appName,
                                            @PathVariable String instanceId,
                                            @PathVariable String executorName,
                                            @Valid @RequestBody ResizeDtpExecutorDTO body) {
        return manage.resizeExecutor(toResizeCommand(appName, instanceId, executorName, body));
    }

    @PostMapping("/apps/{appName}/executors/{executorName}/resize")
    @Operation(operationId = "tianxuanDtpBatchResizeExecutorV1", summary = "Resize an executor across all live instances of an application", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:resize')")
    @PermissionResource(key = "tianxuan-service.api.dtp.executors.batch-resize", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.executors.batch-resize", oauthScopes = {"tianxuan-service:dtp:resize"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:resize"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.executors.batch-resize", permission = "tianxuan-service:dtp:resize", name = "Batch Resize DTP Executor")
    @TianquanDataScope(
            menu = "tianxuan.page.dtp.executors",
            fallbackMenus = {"tianxuan.page.dashboard"},
            action = "tianxuan:dtp:tune",
            mode = TianquanDataScope.Mode.WRITE
    )
    public DtpPublishOutcome batchResizeExecutor(@PathVariable String appName,
                                                 @PathVariable String executorName,
                                                 @Valid @RequestBody ResizeDtpExecutorDTO body) {
        return manage.batchResizeExecutor(toResizeCommand(appName, null, executorName, body));
    }

    @PostMapping("/apps/{appName}/instances/{instanceId}/executors/{executorName}/virtual-limit")
    @Operation(operationId = "tianxuanDtpVirtualLimitV1", summary = "Update bounded virtual thread executor concurrency limit", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:virtual-limit')")
    @PermissionResource(key = "tianxuan-service.api.dtp.executors.virtual-limit", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.executors.virtual-limit", oauthScopes = {"tianxuan-service:dtp:virtual-limit"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:virtual-limit"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.executors.virtual-limit", permission = "tianxuan-service:dtp:virtual-limit", name = "Update DTP Virtual Limit")
    @TianquanDataScope(
            menu = "tianxuan.page.dtp.executors",
            fallbackMenus = {"tianxuan.page.dashboard"},
            action = "tianxuan:dtp:tune",
            mode = TianquanDataScope.Mode.WRITE
    )
    public DtpPublishOutcome updateVirtualLimit(@PathVariable String appName,
                                                @PathVariable String instanceId,
                                                @PathVariable String executorName,
                                                @Valid @RequestBody UpdateDtpVirtualLimitDTO body) {
        return manage.updateVirtualLimit(UpdateDtpVirtualLimitCommand.builder()
                .appName(appName)
                .instanceId(instanceId)
                .executorName(executorName)
                .concurrencyLimit(body.getConcurrencyLimit())
                .operator(resolveOperator(body.getOperator()))
                .build());
    }

    @GetMapping("/audit-events")
    @Operation(operationId = "tianxuanDtpAuditEventsV1", summary = "Query durable PostgreSQL DTP audit events", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:audit:read')")
    @PermissionResource(key = "tianxuan-service.api.dtp.audit.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.audit.read", oauthScopes = {"tianxuan-service:dtp:audit:read"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:audit:read"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.audit.read", permission = "tianxuan-service:dtp:audit:read", name = "Query DTP Audit Events")
    @TianquanDataScope(menu = "tianxuan.page.dtp.audit")
    public DtpGovernanceDomainService.AuditPage queryAuditEvents(
            @RequestParam(required = false) String appName,
            @RequestParam(required = false) String instanceId,
            @RequestParam(required = false) String executorName,
            @RequestParam(required = false) String operator,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return manage.queryAuditRecords(DtpAuditQuery.builder()
                .appName(appName)
                .instanceId(instanceId)
                .executorName(executorName)
                .operator(operator)
                .page(page)
                .size(size)
                .build());
    }

    @GetMapping("/redis-events")
    @Operation(operationId = "tianxuanDtpRedisEventsV1", summary = "Query short-term Redis DTP execution receipts by UTC date (yyyyMMdd)", tags = "Tianxuan DTP")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:dtp:audit:read')")
    @PermissionResource(key = "tianxuan-service.api.dtp.redis-events.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.dtp.redis-events.read", oauthScopes = {"tianxuan-service:dtp:audit:read"})
    @RequiresPermissions(codes = {"tianxuan-service:dtp:audit:read"})
    @RBACAPIResource(code = "tianxuan-service.api.dtp.redis-events.read", permission = "tianxuan-service:dtp:audit:read", name = "Query Redis DTP Events")
    @TianquanDataScope(menu = "tianxuan.page.dtp.audit")
    public List<DtpAuditRecord> queryRedisEvents(@RequestParam String appName, @RequestParam String date) {
        return manage.queryRedisAuditEvents(appName, date);
    }

    private ResizeDtpExecutorCommand toResizeCommand(String appName,
                                                     String instanceId,
                                                     String executorName,
                                                     ResizeDtpExecutorDTO body) {
        return ResizeDtpExecutorCommand.builder()
                .appName(appName)
                .instanceId(instanceId)
                .executorName(executorName)
                .executorKind(body.getExecutorKind())
                .corePoolSize(body.getCorePoolSize())
                .maximumPoolSize(body.getMaximumPoolSize())
                .keepAliveSeconds(body.getKeepAliveSeconds())
                .allowCoreThreadTimeOut(body.getAllowCoreThreadTimeOut())
                .queueCapacity(body.getQueueCapacity())
                .operator(resolveOperator(body.getOperator()))
                .build();
    }

    private String resolveOperator(String fallback) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && StringUtils.hasText(auth.getName())
                && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return StringUtils.hasText(fallback) ? fallback : "system";
    }
}
