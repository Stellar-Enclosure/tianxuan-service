package top.egon.cola.platform.tianxuan.adapter.logs.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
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
import top.egon.cola.platform.tianxuan.adapter.logs.pojo.dto.SystemLogContextDTO;
import top.egon.cola.platform.tianxuan.application.logs.manage.SystemLogObservabilityManage;
import top.egon.cola.platform.tianxuan.common.enums.OrganizationFailureType;
import top.egon.cola.platform.tianxuan.common.exception.OrganizationApplicationException;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogContextQuery;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogFacetSnapshot;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogQueryReport;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogSearchCriteria;

import java.time.Instant;
import java.time.format.DateTimeParseException;

/**
 * Tianxuan Unified System Runtime Logs REST endpoints backed by read-only Grafana Loki 3.7 queries.
 */
@RestController("tianxuanSystemLogController")
@RequestMapping("/api/v1/tianxuan/logs")
@Tag(name = "tianxuan")
@EgonApiCatalog(
        businessDomainCode = "xingyuan",
        businessDomainName = "平台治理域",
        entityDomainCode = "tianxuan",
        entityDomainName = "天璇动态线程池与集群治理域",
        interfaceGroupCode = "tianxuan")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@SecurityRequirement(name = "nativeBearer")
@TianquanDataScope(menu = "tianxuan.page.logs")
public class TianxuanSystemLogController {

    @Qualifier("systemLogObservabilityManage")
    private final SystemLogObservabilityManage manage;

    @GetMapping("/facets")
    @Operation(operationId = "tianxuanLogsGetFacetsV1", summary = "Discover runtime log filter facets across Pods, platform services, Ceph, and OS", tags = "Tianxuan Logs")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:logs:read')")
    @PermissionResource(key = "tianxuan-service.api.logs.facets.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.logs.facets.read", oauthScopes = {"tianxuan-service:logs:read"})
    @RequiresPermissions(codes = {"tianxuan-service:logs:read"})
    @RBACAPIResource(code = "tianxuan-service.api.logs.facets.read", permission = "tianxuan-service:logs:read", name = "Get Runtime Log Filter Facets")
    public SystemLogFacetSnapshot getFacets(@RequestParam(required = false) String namespace,
                                            @RequestParam(required = false) String pod) {
        return manage.getFacets(namespace, pod);
    }

    @GetMapping("/query")
    @Operation(operationId = "tianxuanLogsQueryV1", summary = "Query unified system runtime logs and server-side volume histogram", tags = "Tianxuan Logs")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:logs:read')")
    @PermissionResource(key = "tianxuan-service.api.logs.query.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.logs.query.read", oauthScopes = {"tianxuan-service:logs:read"})
    @RequiresPermissions(codes = {"tianxuan-service:logs:read"})
    @RBACAPIResource(code = "tianxuan-service.api.logs.query.read", permission = "tianxuan-service:logs:read", name = "Query System Runtime Logs")
    public SystemLogQueryReport queryLogs(@RequestParam(required = false, defaultValue = "PODS") String category,
                                          @RequestParam(required = false) String platformSource,
                                          @RequestParam(required = false) String osSource,
                                          @RequestParam(required = false) String namespace,
                                          @RequestParam(required = false) String pod,
                                          @RequestParam(required = false) String container,
                                          @RequestParam(required = false) String host,
                                          @RequestParam(required = false) String service,
                                          @RequestParam(required = false) String node,
                                          @RequestParam(required = false) String unit,
                                          @RequestParam(required = false) String cephDaemon,
                                          @RequestParam(required = false) String level,
                                          @RequestParam(required = false) String traceId,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String startTime,
                                          @RequestParam(required = false) String endTime,
                                          @RequestParam(required = false) Integer lookbackMinutes,
                                          @RequestParam(required = false) Integer limit,
                                          @RequestParam(required = false, defaultValue = "BACKWARD") String direction) {
        SystemLogSearchCriteria criteria = SystemLogSearchCriteria.builder()
                .category(category)
                .platformSource(platformSource)
                .osSource(osSource)
                .namespace(namespace)
                .pod(pod)
                .container(container)
                .host(host)
                .service(service)
                .node(node)
                .unit(unit)
                .cephDaemon(cephDaemon)
                .level(level)
                .traceId(traceId)
                .keyword(keyword)
                .startTime(parseOptionalInstant("startTime", startTime))
                .endTime(parseOptionalInstant("endTime", endTime))
                .lookbackMinutes(lookbackMinutes)
                .limit(limit)
                .direction(direction)
                .build();
        return manage.queryLogs(criteria);
    }

    @PostMapping("/context")
    @Operation(operationId = "tianxuanLogsQueryContextV1", summary = "Fetch surrounding context log lines around an anchor timestamp", tags = "Tianxuan Logs")
    @EgonGatewayPolicy(exposure = EgonGatewayPolicy.Exposure.EXTERNAL)
    @PreAuthorize("hasAuthority('SCOPE_tianxuan-service:logs:read')")
    @PermissionResource(key = "tianxuan-service.api.logs.context.read", type = ResourceType.API, labelPage = "tianxuan-service.permissions", labelKey = "api.logs.context.read", oauthScopes = {"tianxuan-service:logs:read"})
    @RequiresPermissions(codes = {"tianxuan-service:logs:read"})
    @RBACAPIResource(code = "tianxuan-service.api.logs.context.read", permission = "tianxuan-service:logs:read", name = "Query System Log Context")
    public SystemLogQueryReport queryContext(@Valid @RequestBody SystemLogContextDTO dto) {
        return manage.queryContext(SystemLogContextQuery.builder()
                .anchorTimestampNs(dto.getAnchorTimestampNs())
                .windowSeconds(dto.getWindowSeconds())
                .limit(dto.getLimit())
                .streamLabels(dto.getStreamLabels())
                .build());
    }

    private static Instant parseOptionalInstant(String field, String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new OrganizationApplicationException(
                    OrganizationFailureType.VALIDATION,
                    "LOGS_INVALID_TIMESTAMP",
                    "时间参数 " + field + " 必须为 ISO-8601 UTC 字符串: " + raw
            );
        }
    }
}
