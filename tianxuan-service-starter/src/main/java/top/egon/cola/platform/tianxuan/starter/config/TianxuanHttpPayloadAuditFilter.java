package top.egon.cola.platform.tianxuan.starter.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UrlPathHelper;
import top.egon.cola.component.yuheng.openapi.webmvc.YuhengHttpPayloadAuditFilter;

/** Preserve shared HTTP audit metadata while observation content stays in its permission-scoped store. */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "egon.cola.component.yuheng.audit-log", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class TianxuanHttpPayloadAuditFilter extends YuhengHttpPayloadAuditFilter {
    private static final String OBSERVATIONS_PATH = "/api/v1/tianxuan/agent-observations";

    @Autowired
    public TianxuanHttpPayloadAuditFilter(Environment environment, ObjectProvider<ObjectMapper> objectMapperProvider) {
        super(serviceName(environment), environment.getProperty("egon.cola.component.yuheng.audit-log.max-body-bytes",
                Integer.class, 8192), objectMapperProvider.getIfAvailable(ObjectMapper::new));
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (isObservationPath(request)) {
            // A run ID may have a static-resource suffix even though it is an authenticated API resource.
            return "OPTIONS".equalsIgnoreCase(request.getMethod());
        }
        return super.shouldNotFilter(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!isObservationPath(request)) {
            super.doFilterInternal(request, response, filterChain);
            return;
        }
        // The shared filter drains small unread request bodies. Expose no body length to that private audit wrapper
        // and pass the original request/response to the rest of the security and application filter chain.
        var metadataRequest = new HttpServletRequestWrapper(request) {
            @Override
            public long getContentLengthLong() {
                return -1L;
            }
        };
        super.doFilterInternal(metadataRequest, response, (ignoredRequest, ignoredResponse) ->
                filterChain.doFilter(request, response));
    }

    private static boolean isObservationPath(HttpServletRequest request) {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        return OBSERVATIONS_PATH.equals(path) || path.startsWith(OBSERVATIONS_PATH + "/");
    }

    private static String serviceName(Environment environment) {
        String applicationCode = environment.getProperty("egon.cola.component.yuheng.openapi.application-code");
        if (applicationCode != null && !applicationCode.isBlank()) {
            return applicationCode;
        }
        String name = environment.getProperty("spring.application.name");
        return name == null || name.isBlank() ? "stellar-service" : name;
    }
}
