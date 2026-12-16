package top.egon.cola.platform.tianxuan.adapter.k8s.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
import top.egon.cola.platform.tianxuan.application.k8s.manage.K8sObservabilityManage;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sConfigMapSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sEventSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOperationOutcome;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOverviewReport;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodLogSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sPodSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sServiceSnapshot;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadDetail;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sWorkloadSnapshot;

import java.util.List;

/**
 * Tianxuan Kubernetes Runtime Console REST endpoints (Phase 1 read-only observation + Phase 2 logs & GitOps-safe ops).
 */
@RestController("tianxuanK8sController")
@RequestMapping("/api/v1/tianxuan/k8s")
@Tag(name = "tianxuan")
@EgonApiCatalog(
        businessDomainCode = "xingyuan",
        businessDomainName = "平台治理域",
        entityDomainCode = "tianxuan",
        entityDomainName = "天璇动态线程池与集群治理域",
        interfaceGroupCode = "tianxuan")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@SecurityRequirement(name = "nativeBearer")
public class TianxuanK8sController {

    @Qualifier("k8sObservabilityManage")
    private final K8sObservabilityManage manage;

    @GetMapping("/namespaces")
    @Operation(operationId = "tianxuanK8sListNamespacesV1", summary = "List managed Kubernetes namespaces", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.namespaces.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.namespaces.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.namespaces.read", permission = "tianxuan-service:k8s:read", name = "List K8s Namespaces")
    @TianquanDataScope(
            menu = "tianxuan.page.dashboard",
            fallbackMenus = {
                    "tianxuan.page.k8s.workloads",
                    "tianxuan.page.k8s.services",
                    "tianxuan.page.k8s.pods",
                    "tianxuan.page.k8s.events",
                    "tianxuan.page.k8s.configmaps"
            }
    )
    public List<String> listNamespaces() {
        return manage.listNamespaces();
    }

    @GetMapping("/overview")
    @Operation(operationId = "tianxuanK8sOverviewV1", summary = "Get Kubernetes runtime overview report", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.overview.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.overview.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.overview.read", permission = "tianxuan-service:k8s:read", name = "Get K8s Overview Report")
    @TianquanDataScope(
            menu = "tianxuan.page.dashboard",
            fallbackMenus = {
                    "tianxuan.page.k8s.workloads",
                    "tianxuan.page.k8s.services",
                    "tianxuan.page.k8s.pods",
                    "tianxuan.page.k8s.events",
                    "tianxuan.page.k8s.configmaps"
            }
    )
    public K8sOverviewReport getOverview(@RequestParam(required = false) String namespace) {
        return manage.getOverviewReport(namespace);
    }

    @GetMapping("/workloads")
    @Operation(operationId = "tianxuanK8sListWorkloadsV1", summary = "List Kubernetes workloads", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.workloads.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.workloads.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.workloads.read", permission = "tianxuan-service:k8s:read", name = "List K8s Workloads")
    @TianquanDataScope(menu = "tianxuan.page.k8s.workloads")
    public List<K8sWorkloadSnapshot> listWorkloads(@RequestParam(required = false) String namespace,
                                                   @RequestParam(required = false) String kind,
                                                   @RequestParam(required = false) String keyword) {
        return manage.listWorkloads(namespace, kind, keyword);
    }

    @GetMapping("/workloads/{namespace}/{kind}/{name}")
    @Operation(operationId = "tianxuanK8sGetWorkloadDetailV1", summary = "Get Kubernetes workload detail", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.workload-detail.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.workload-detail.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.workload-detail.read", permission = "tianxuan-service:k8s:read", name = "Get K8s Workload Detail")
    @TianquanDataScope(menu = "tianxuan.page.k8s.workloads")
    public ResponseEntity<K8sWorkloadDetail> getWorkloadDetail(@PathVariable String namespace,
                                                               @PathVariable String kind,
                                                               @PathVariable String name) {
        return manage.getWorkloadDetail(namespace, kind, name)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/services")
    @Operation(operationId = "tianxuanK8sListServicesV1", summary = "List Kubernetes Services and dynamic EndpointSlices", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.services.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.services.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.services.read", permission = "tianxuan-service:k8s:read", name = "List K8s Services & Endpoints")
    @TianquanDataScope(menu = "tianxuan.page.k8s.services")
    public List<K8sServiceSnapshot> listServices(@RequestParam(required = false) String namespace,
                                                 @RequestParam(required = false) String appCode,
                                                 @RequestParam(required = false) String keyword) {
        return manage.listServices(namespace, appCode, keyword);
    }

    @GetMapping("/pods")
    @Operation(operationId = "tianxuanK8sListPodsV1", summary = "List Kubernetes Pods and container health states", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.pods.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.pods.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.pods.read", permission = "tianxuan-service:k8s:read", name = "List K8s Pods")
    @TianquanDataScope(menu = "tianxuan.page.k8s.pods")
    public List<K8sPodSnapshot> listPods(@RequestParam(required = false) String namespace,
                                         @RequestParam(required = false) String workload,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String keyword) {
        return manage.listPods(namespace, workload, status, keyword);
    }

    @GetMapping("/pods/{namespace}/{podName}/logs")
    @Operation(operationId = "tianxuanK8sGetPodLogsV1", summary = "Fetch bounded Kubernetes Pod container logs", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.pod-logs.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.pod-logs.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.pod-logs.read", permission = "tianxuan-service:k8s:read", name = "Get K8s Pod Logs")
    @TianquanDataScope(menu = "tianxuan.page.k8s.pods", action = "tianxuan:k8s:pod:logs")
    public K8sPodLogSnapshot getPodLogs(@PathVariable String namespace,
                                        @PathVariable String podName,
                                        @RequestParam(required = false) String container,
                                        @RequestParam(required = false) Integer tailLines,
                                        @RequestParam(required = false) Integer sinceSeconds,
                                        @RequestParam(defaultValue = "true") boolean timestamps) {
        return manage.getPodLogs(namespace, podName, container, tailLines, sinceSeconds, timestamps);
    }

    @GetMapping("/events")
    @Operation(operationId = "tianxuanK8sListEventsV1", summary = "List Kubernetes namespace Events", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.events.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.events.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.events.read", permission = "tianxuan-service:k8s:read", name = "List K8s Events")
    @TianquanDataScope(menu = "tianxuan.page.k8s.events")
    public List<K8sEventSnapshot> listEvents(@RequestParam(required = false) String namespace,
                                             @RequestParam(required = false) String type,
                                             @RequestParam(required = false) String involvedKind,
                                             @RequestParam(required = false) String involvedName,
                                             @RequestParam(required = false) String keyword) {
        return manage.listEvents(namespace, type, involvedKind, involvedName, keyword);
    }

    @GetMapping("/configmaps")
    @Operation(operationId = "tianxuanK8sListConfigMapsV1", summary = "List read-only Kubernetes ConfigMaps", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.configmaps.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.configmaps.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.configmaps.read", permission = "tianxuan-service:k8s:read", name = "List K8s ConfigMaps")
    @TianquanDataScope(menu = "tianxuan.page.k8s.configmaps")
    public List<K8sConfigMapSnapshot> listConfigMaps(@RequestParam(required = false) String namespace,
                                                     @RequestParam(required = false) String keyword) {
        return manage.listConfigMaps(namespace, keyword);
    }

    @GetMapping("/configmaps/{namespace}/{name}")
    @Operation(operationId = "tianxuanK8sGetConfigMapV1", summary = "Get read-only Kubernetes ConfigMap data", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:read')")
    @PermissionResource(key = "tianxuan-service.api.k8s.configmap-detail.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.configmap-detail.read", oauthScopes = {"tianxuan-service:k8s:read"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:read"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.configmap-detail.read", permission = "tianxuan-service:k8s:read", name = "Get K8s ConfigMap Detail")
    @TianquanDataScope(menu = "tianxuan.page.k8s.configmaps")
    public ResponseEntity<K8sConfigMapSnapshot> getConfigMap(@PathVariable String namespace,
                                                             @PathVariable String name) {
        return manage.getConfigMap(namespace, name)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/workloads/{namespace}/{kind}/{name}/restart")
    @Operation(operationId = "tianxuanK8sRestartWorkloadV1", summary = "Trigger GitOps-safe rolling restart on Deployment or StatefulSet", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:ops')")
    @PermissionResource(key = "tianxuan-service.api.k8s.workloads.restart", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.workloads.restart", oauthScopes = {"tianxuan-service:k8s:ops"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:ops"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.workloads.restart", permission = "tianxuan-service:k8s:ops", name = "Rolling Restart K8s Workload")
    @TianquanDataScope(menu = "tianxuan.page.k8s.workloads", action = "tianxuan:k8s:workload:restart", mode = TianquanDataScope.Mode.WRITE)
    public K8sOperationOutcome restartWorkload(@PathVariable String namespace,
                                               @PathVariable String kind,
                                               @PathVariable String name) {
        return manage.restartWorkload(namespace, kind, name, resolveOperator());
    }

    @PostMapping("/cronjobs/{namespace}/{name}/trigger")
    @Operation(operationId = "tianxuanK8sTriggerCronJobV1", summary = "Manually create a one-shot Job from a Kubernetes CronJob", tags = "Tianxuan K8s")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:k8s:ops')")
    @PermissionResource(key = "tianxuan-service.api.k8s.cronjobs.trigger", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.k8s.cronjobs.trigger", oauthScopes = {"tianxuan-service:k8s:ops"})
    @RequiresPermissions(codes = {"tianxuan-service:k8s:ops"})
    @RBACAPIResource(code = "tianxuan-service.api.k8s.cronjobs.trigger", permission = "tianxuan-service:k8s:ops", name = "Trigger K8s CronJob")
    @TianquanDataScope(menu = "tianxuan.page.k8s.workloads", action = "tianxuan:k8s:cronjob:trigger", mode = TianquanDataScope.Mode.WRITE)
    public K8sOperationOutcome triggerCronJob(@PathVariable String namespace,
                                              @PathVariable String name) {
        return manage.triggerCronJob(namespace, name, resolveOperator());
    }

    private String resolveOperator() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && StringUtils.hasText(auth.getName())
                && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return "system";
    }
}
