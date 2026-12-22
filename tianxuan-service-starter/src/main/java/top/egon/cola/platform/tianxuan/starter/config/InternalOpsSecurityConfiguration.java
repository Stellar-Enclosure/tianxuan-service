package top.egon.cola.platform.tianxuan.starter.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerificationException;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanVerifiedJwtVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.platform.tianxuan.adapter.filter.OrganizationAuthContextFilter;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stateless security chain used when Tianquan-Shoubing legacy OAuth2 resource filter is disabled,
 * supporting direct Tianquan unified portal session verification and Control-tenant K8s RBAC gating.
 */
@Slf4j
@Configuration(value = "internalOpsSecurityConfiguration", proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "egon.cola.platform.tianquan.shoubing", name = "enabled", havingValue = "false")
public class InternalOpsSecurityConfiguration {

    @Bean("internalOpsSecurityFilterChain")
    @Order(Ordered.LOWEST_PRECEDENCE)
    SecurityFilterChain internalOpsSecurityFilterChain(
            HttpSecurity http,
            @Qualifier("jacksonObjectMapper") ObjectMapper objectMapper,
            @Value("${tianxuan.security.tianquan-session.enabled:false}") boolean tianquanSessionEnabled,
            @Value("${tianxuan.security.tianquan-session.base-url:http://tianquan-service.ziwei-test.svc.cluster.local:18120}") String tianquanBaseUrl,
            @Value("${tianxuan.security.tianquan-session.control-tenant-id:1}") long controlTenantId,
            ObjectProvider<TianquanJwtVerifier> tianquanJwtVerifiers,
            ObjectProvider<TianquanDataScopeProvider> tianquanDataScopeProviders,
            ObjectProvider<TianquanAuthProperties> tianquanAuthProperties) throws Exception {
        TianquanAuthProperties authProps = tianquanAuthProperties.getIfAvailable();
        if (authProps != null
                && !StringUtils.hasText(authProps.getDataScope().getBaseUrl())
                && StringUtils.hasText(tianquanBaseUrl)) {
            authProps.getDataScope().setBaseUrl(tianquanBaseUrl.trim());
        }
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll();
                    if (tianquanSessionEnabled) {
                        authorize.requestMatchers("/api/v1/tianxuan/**").authenticated();
                    } else {
                        authorize.requestMatchers("/api/v1/tianxuan/agent-observations/**").denyAll();
                        authorize.requestMatchers("/api/v1/tianxuan/**").permitAll();
                    }
                    authorize.anyRequest().denyAll();
                });
        if (tianquanSessionEnabled) {
            http.addFilterBefore(
                    new TianquanSessionBearerFilter(
                            tianquanBaseUrl,
                            controlTenantId,
                            objectMapper,
                            tianquanJwtVerifiers.getIfAvailable(),
                            tianquanDataScopeProviders,
                            tianquanAuthProperties),
                    AnonymousAuthenticationFilter.class
            );
        }
        return http.build();
    }

    @Bean("internalOpsDisableAuthContextFilterRegistration")
    FilterRegistrationBean<OrganizationAuthContextFilter> disableAuthContextFilterRegistration(
            @Qualifier("organizationAuthContextFilter") OrganizationAuthContextFilter filter) {
        FilterRegistrationBean<OrganizationAuthContextFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean("internalOpsTenantMdcFilterRegistration")
    FilterRegistrationBean<OncePerRequestFilter> internalOpsTenantMdcFilterRegistration() {
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request,
                                            HttpServletResponse response,
                                            FilterChain filterChain) throws ServletException, IOException {
                boolean addedTenant = false;
                boolean addedUser = false;
                if (!StringUtils.hasText(MDC.get("tenantId"))) {
                    String header = request.getHeader("X-Tenant-Id");
                    MDC.put("tenantId", StringUtils.hasText(header) ? header.trim() : "1");
                    addedTenant = true;
                }
                if (!StringUtils.hasText(MDC.get("userId"))) {
                    MDC.put("userId", "system");
                    addedUser = true;
                }
                try {
                    filterChain.doFilter(request, response);
                } finally {
                    if (addedTenant) {
                        MDC.remove("tenantId");
                    }
                    if (addedUser) {
                        MDC.remove("userId");
                    }
                }
            }
        });
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        return registration;
    }

    static final class TianquanSessionBearerFilter extends OncePerRequestFilter {

        private static final long CACHE_TTL_MS = 5_000L;
        private static final String DATA_SCOPE_APP_CODE = "tianxuan";

        private final String tianquanBaseUrl;
        private final long controlTenantId;
        private final ObjectMapper objectMapper;
        private final TianquanJwtVerifier jwtVerifier;
        private final ObjectProvider<TianquanDataScopeProvider> dataScopeProviderObjectProvider;
        private final TianquanDataScopeProvider directDataScopeProvider;
        private final ObjectProvider<TianquanAuthProperties> authPropertiesObjectProvider;
        private final HttpClient httpClient;
        private final ConcurrentHashMap<String, CachedSessionActor> cache = new ConcurrentHashMap<>();

        TianquanSessionBearerFilter(String tianquanBaseUrl, long controlTenantId, ObjectMapper objectMapper, TianquanJwtVerifier jwtVerifier) {
            this(tianquanBaseUrl, controlTenantId, objectMapper, jwtVerifier, null, null, null);
        }

        TianquanSessionBearerFilter(
                String tianquanBaseUrl,
                long controlTenantId,
                ObjectMapper objectMapper,
                TianquanJwtVerifier jwtVerifier,
                ObjectProvider<TianquanDataScopeProvider> dataScopeProviderObjectProvider,
                ObjectProvider<TianquanAuthProperties> authPropertiesObjectProvider) {
            this(tianquanBaseUrl, controlTenantId, objectMapper, jwtVerifier, dataScopeProviderObjectProvider, null, authPropertiesObjectProvider);
        }

        TianquanSessionBearerFilter(
                String tianquanBaseUrl,
                long controlTenantId,
                ObjectMapper objectMapper,
                TianquanJwtVerifier jwtVerifier,
                TianquanDataScopeProvider directDataScopeProvider) {
            this(tianquanBaseUrl, controlTenantId, objectMapper, jwtVerifier, null, directDataScopeProvider, null);
        }

        private TianquanSessionBearerFilter(
                String tianquanBaseUrl,
                long controlTenantId,
                ObjectMapper objectMapper,
                TianquanJwtVerifier jwtVerifier,
                ObjectProvider<TianquanDataScopeProvider> dataScopeProviderObjectProvider,
                TianquanDataScopeProvider directDataScopeProvider,
                ObjectProvider<TianquanAuthProperties> authPropertiesObjectProvider) {
            this.tianquanBaseUrl = tianquanBaseUrl == null ? "" : tianquanBaseUrl.replaceAll("/+$", "");
            this.controlTenantId = controlTenantId;
            this.objectMapper = objectMapper;
            this.jwtVerifier = jwtVerifier;
            this.dataScopeProviderObjectProvider = dataScopeProviderObjectProvider;
            this.directDataScopeProvider = directDataScopeProvider;
            this.authPropertiesObjectProvider = authPropertiesObjectProvider;
            this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        }

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            String path = request.getRequestURI();
            return path == null || !path.startsWith("/api/v1/tianxuan/");
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request,
                                        HttpServletResponse response,
                                        FilterChain filterChain) throws ServletException, IOException {
            String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader == null || !authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
                writeJsonError(response, 401, "AUTHENTICATION_REQUIRED", "请先使用星垣统一身份登录工作台");
                return;
            }
            String token = authHeader.substring(7).trim();
            if (token.isEmpty()) {
                writeJsonError(response, 401, "INVALID_TOKEN", "访问令牌不能为空");
                return;
            }
            if (request.getRequestURI().startsWith("/api/v1/tianxuan/agent-observations")) {
                handleAgentObservation(token, request, response, filterChain);
                return;
            }
            SessionActor actor;
            TianquanMeDataScopeVO meDataScope;
            try {
                actor = resolveActor(token, request);
                meDataScope = resolveDataScope(token, actor);
            } catch (SessionVerificationFailure failure) {
                writeJsonError(response, failure.httpStatus, failure.code, failure.getMessage());
                return;
            }

            boolean canAccessTianxuan = actor.superAdmin() || actor.subscribedApps().contains("tianxuan");
            if (!canAccessTianxuan) {
                writeJsonError(response, 403, "TIANXUAN_ACCESS_DENIED", "当前账号未订阅或无权访问天璇运行治理工作台");
                return;
            }

            String uri = request.getRequestURI();
            if (uri != null && uri.startsWith("/api/v1/tianxuan/k8s/")) {
                if (actor.tenantId() != controlTenantId || !actor.superAdmin()) {
                    writeJsonError(response, 403, "K8S_CONTROL_ADMIN_REQUIRED",
                            "Kubernetes 运行面板仅限平台治理中心 (control) 系统管理员或系统运维人员访问");
                    return;
                }
            }
            if (uri != null && (uri.startsWith("/api/v1/tianxuan/logs/") || "/api/v1/tianxuan/logs".equals(uri))) {
                if (actor.tenantId() != controlTenantId || !actor.superAdmin()) {
                    writeJsonError(response, 403, "LOGS_CONTROL_ADMIN_REQUIRED",
                            "系统运行日志中心仅限平台治理中心 (control) 系统管理员或系统运维人员访问");
                    return;
                }
            }

            List<SimpleGrantedAuthority> authorities = List.of(
                    new SimpleGrantedAuthority("SCOPE_tianxuan-service:dtp:read"),
                    new SimpleGrantedAuthority("SCOPE_tianxuan-service:dtp:resize"),
                    new SimpleGrantedAuthority("SCOPE_tianxuan-service:dtp:virtual-limit"),
                    new SimpleGrantedAuthority("SCOPE_tianxuan-service:dtp:audit:read"),
                    new SimpleGrantedAuthority("SCOPE_tianxuan-service:k8s:read"),
                    new SimpleGrantedAuthority("SCOPE_tianxuan-service:k8s:ops"),
                    new SimpleGrantedAuthority("SCOPE_tianxuan-service:logs:read")
            );
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(actor.username(), null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);

            String prevTenant = MDC.get("tenantId");
            String prevUser = MDC.get("userId");
            MDC.put("tenantId", Long.toString(actor.tenantId()));
            MDC.put("userId", "user:" + actor.username());
            try (TianquanDataScopeContext.ScopeToken ignored =
                         meDataScope != null ? TianquanDataScopeContext.openActor(meDataScope) : null) {
                filterChain.doFilter(request, response);
            } finally {
                SecurityContextHolder.clearContext();
                if (prevTenant != null) {
                    MDC.put("tenantId", prevTenant);
                } else {
                    MDC.remove("tenantId");
                }
                if (prevUser != null) {
                    MDC.put("userId", prevUser);
                } else {
                    MDC.remove("userId");
                }
            }
        }

        /** Strict observation boundary: no legacy session fallback and no blanket scopes. */
        private void handleAgentObservation(String token, HttpServletRequest request, HttpServletResponse response,
                FilterChain chain) throws IOException, ServletException {
            if (jwtVerifier == null || !jwtVerifier.isTianquanJwt(token)) {
                writeJsonError(
                        response, 401, "AUTHENTICATION_REQUIRED", "Agent observation requires a Tianquan access JWT");
                return;
            }
            final TianquanVerifiedJwtVO jwt;
            try {
                jwt = jwtVerifier.verifyAccessToken(token);
            } catch (TianquanJwtVerificationException failure) {
                writeJsonError(response, 401, "INVALID_TOKEN", "Agent observation token invalid");
                return;
            }
            String path = request.getRequestURI();
            String tenantHeader = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_ID);
            TianquanMeDataScopeVO scope;
            String permission;
            String auditUser;
            if ("POST".equals(request.getMethod()) && "/api/v1/tianxuan/agent-observations/events".equals(path)) {
                if (jwt.kind() != TianquanVerifiedJwtVO.TokenKind.SERVICE_ACCESS
                        || !"tianji-agent-m2m".equals(jwt.clientId()) || !jwt.audience().contains("tianxuan")
                        || !jwt.scopes().contains("tianxuan:agent:ingest")) {
                    writeJsonError(response, 403, "AGENT_OBSERVATION_INGEST_DENIED",
                            "Agent observation service not authorized");
                    return;
                }
                long tenantId;
                try {
                    tenantId = Long.parseLong(tenantHeader);
                } catch (NumberFormatException failure) {
                    writeJsonError(response, 403, "TENANT_MISMATCH", "Positive tenant is required");
                    return;
                }
                if (tenantId <= 0 || !String.valueOf(tenantId).equals(tenantHeader)
                        || (jwt.tenantId() != null && jwt.tenantId() != tenantId)) {
                    writeJsonError(response, 403, "TENANT_MISMATCH", "Observation tenant not authorized");
                    return;
                }
                scope = TianquanMeDataScopeVO.serviceAll(tenantId, "", jwt.clientId());
                permission = "SCOPE_tianxuan:agent:ingest";
                auditUser = "client:" + jwt.clientId();
            } else if ("GET".equals(request.getMethod())
                    && (path.equals("/api/v1/tianxuan/agent-observations/runs")
                            || path.equals("/api/v1/tianxuan/agent-observations/summary")
                            || path.startsWith("/api/v1/tianxuan/agent-observations/runs/"))) {
                if (jwt.kind() != TianquanVerifiedJwtVO.TokenKind.USER_ACCESS || jwt.tenantId() == null
                        || jwt.tenantId() <= 0 || jwt.userId() == null || jwt.userId() <= 0
                        || (tenantHeader != null && !String.valueOf(jwt.tenantId()).equals(tenantHeader))) {
                    writeJsonError(response, 403, "AGENT_OBSERVATION_READ_DENIED",
                            "Observation user or tenant not authorized");
                    return;
                }
                SessionActor actor = new SessionActor(jwt.tenantId(), jwt.tenantCode(), jwt.superAdmin(), false, null,
                        jwt.username(), Set.of("tianxuan"));
                try {
                    scope = resolveDataScope(token, actor);
                } catch (SessionVerificationFailure failure) {
                    writeJsonError(response, failure.httpStatus, failure.code, failure.getMessage());
                    return;
                }
                if (scope == null || scope.serviceAccount() || scope.tenantId() != jwt.tenantId()
                        || !jwt.userId().equals(scope.userId())
                        || (!scope.superAdmin()
                                && (!scope.subscribedApps().contains("tianxuan")
                                        || (!scope.pageCodes().contains("tianxuan.page.agent-observations")
                                                && !scope.menuScopes().containsKey(
                                                        "tianxuan.page.agent-observations"))))) {
                    writeJsonError(response, 403, "AGENT_OBSERVATION_READ_DENIED",
                            "Observation user or data scope not authorized");
                    return;
                }
                permission = "SCOPE_tianxuan:agent:read";
                auditUser = "user:" + jwt.userId();
            } else {
                writeJsonError(response, 403, "AGENT_OBSERVATION_METHOD_DENIED", "Observation method not authorized");
                return;
            }
            var auth = new UsernamePasswordAuthenticationToken(
                    auditUser, null, List.of(new SimpleGrantedAuthority(permission)));
            SecurityContextHolder.getContext().setAuthentication(auth);
            String previousTenant = MDC.get("tenantId");
            String previousUser = MDC.get("userId");
            MDC.put("tenantId", String.valueOf(scope.tenantId()));
            MDC.put("userId", auditUser);
            try (var ignored = TianquanDataScopeContext.openActor(scope)) {
                chain.doFilter(request, response);
            } finally {
                SecurityContextHolder.clearContext();
                if (previousTenant == null) {
                    MDC.remove("tenantId");
                } else {
                    MDC.put("tenantId", previousTenant);
                }
                if (previousUser == null) {
                    MDC.remove("userId");
                } else {
                    MDC.put("userId", previousUser);
                }
            }
        }

        @SuppressWarnings("unchecked")
        private SessionActor resolveActor(String token, HttpServletRequest request) {
            if (jwtVerifier != null && jwtVerifier.isTianquanJwt(token)) {
                return verifyTianquanJwtLocally(token, request);
            }
            String key = sha256(token);
            long now = System.currentTimeMillis();
            CachedSessionActor cached = cache.get(key);
            if (cached != null && cached.expiresAtMs > now) {
                return cached.actor;
            }
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(tianquanBaseUrl + "/api/v1/tianquan/me/permissions"))
                        .timeout(Duration.ofSeconds(3))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                        .GET()
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() == 401) {
                    throw new SessionVerificationFailure(401, "SESSION_EXPIRED", "登录会话已失效，请重新登录");
                }
                if (resp.statusCode() == 403) {
                    throw new SessionVerificationFailure(403, "AUTHORIZATION_DENIED", "天权权限校验未通过");
                }
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                    throw new SessionVerificationFailure(503, "TIANQUAN_UNAVAILABLE", "天权身份服务响应异常 HTTP " + resp.statusCode());
                }
                Map<String, Object> envelope = objectMapper.readValue(resp.body(), new TypeReference<>() {});
                Object dataObj = envelope.get("data");
                if (!(dataObj instanceof Map<?, ?> rawData)) {
                    throw new SessionVerificationFailure(401, "INVALID_IDENTITY", "天权会话数据无效");
                }
                Map<String, Object> data = (Map<String, Object>) rawData;
                long tenantId = data.get("tenantId") instanceof Number n ? n.longValue() : 0L;
                if (tenantId <= 0) {
                    throw new SessionVerificationFailure(401, "INVALID_TENANT", "未能解析当前租户身份");
                }
                boolean superAdmin = Boolean.TRUE.equals(data.get("superAdmin"));
                String username = data.get("username") == null || String.valueOf(data.get("username")).isBlank()
                        ? "user"
                        : String.valueOf(data.get("username")).trim();
                Set<String> apps = new LinkedHashSet<>();
                if (data.get("subscribedApps") instanceof Collection<?> rawApps) {
                    for (Object item : rawApps) {
                        if (item != null && !String.valueOf(item).isBlank()) {
                            apps.add(String.valueOf(item).trim());
                        }
                    }
                }
                SessionActor resolved = new SessionActor(tenantId, "", superAdmin, false, null, username, Set.copyOf(apps));
                if (cache.size() > 512) {
                    cache.clear();
                }
                cache.put(key, new CachedSessionActor(resolved, now + CACHE_TTL_MS));
                return resolved;
            } catch (SessionVerificationFailure ex) {
                throw ex;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new SessionVerificationFailure(503, "TIANQUAN_INTERRUPTED", "天权身份校验请求中断");
            } catch (Exception ex) {
                log.warn("校验天权会话失败 url={}: {}", tianquanBaseUrl, ex.getMessage());
                throw new SessionVerificationFailure(503, "TIANQUAN_UNREACHABLE", "天权身份校验服务暂不可用");
            }
        }

        private SessionActor verifyTianquanJwtLocally(String token, HttpServletRequest request) {
            final TianquanVerifiedJwtVO verified;
            try {
                verified = jwtVerifier.verifyAccessToken(token);
            } catch (TianquanJwtVerificationException ex) {
                throw new SessionVerificationFailure(401, "SESSION_EXPIRED", ex.getMessage());
            }
            if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.USER_ACCESS) {
                String headerTenantId = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_ID);
                if (headerTenantId != null && !headerTenantId.isBlank()
                        && !headerTenantId.trim().equals(String.valueOf(verified.tenantId()))) {
                    throw new SessionVerificationFailure(403, "TENANT_MISMATCH", "请求头租户与当前登录令牌租户不匹配");
                }
                return new SessionActor(
                        verified.tenantId(),
                        verified.tenantCode() == null ? "" : verified.tenantCode(),
                        verified.superAdmin(),
                        false,
                        null,
                        verified.username() == null || verified.username().isBlank() ? "user" : verified.username().trim(),
                        Set.of("tianxuan")
                );
            }
            if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.SERVICE_ACCESS) {
                if (!verified.audience().contains("tianxuan") && !verified.audience().contains("stellar-internal")) {
                    throw new SessionVerificationFailure(403, "AUDIENCE_DENIED", "服务客户端令牌未获授访问天璇资源");
                }
                long tenantId = controlTenantId;
                String headerTenantId = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_ID);
                if (headerTenantId != null && !headerTenantId.isBlank()) {
                    try {
                        tenantId = Long.parseLong(headerTenantId.trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
                String tenantCode = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_CODE);
                return new SessionActor(
                        tenantId,
                        tenantCode == null ? "" : tenantCode.trim(),
                        true,
                        true,
                        verified.clientId(),
                        "client:" + verified.clientId(),
                        Set.of("tianxuan")
                );
            }
            throw new SessionVerificationFailure(401, "INVALID_TOKEN_TYPE", "不支持的天权令牌类型");
        }

        private TianquanMeDataScopeVO resolveDataScope(String token, SessionActor actor) {
            if (actor.serviceAccount()) {
                return TianquanMeDataScopeVO.serviceAll(actor.tenantId(), actor.tenantCode(), actor.clientId());
            }
            TianquanDataScopeProvider provider = directDataScopeProvider != null
                    ? directDataScopeProvider
                    : (dataScopeProviderObjectProvider != null ? dataScopeProviderObjectProvider.getIfAvailable() : null);
            if (provider == null) {
                return null;
            }
            TianquanAuthProperties props = authPropertiesObjectProvider != null
                    ? authPropertiesObjectProvider.getIfAvailable()
                    : null;
            boolean failClosed = props == null || props.getDataScope().isFailClosed();
            try {
                var scope = provider.load(token, DATA_SCOPE_APP_CODE).orElse(null);
                if (scope == null && failClosed) {
                    throw new SessionVerificationFailure(403, "DATA_SCOPE_UNAVAILABLE", "无法获取天权数据权限快照");
                }
                return scope;
            } catch (SessionVerificationFailure ex) {
                throw ex;
            } catch (RuntimeException ex) {
                if (failClosed) {
                    log.warn("加载天权 DataScope 快照失败 (failClosed=true): {}", ex.getMessage());
                    throw new SessionVerificationFailure(403, "DATA_SCOPE_UNAVAILABLE", "无法获取天权数据权限快照");
                }
                log.warn("加载天权 DataScope 快照失败 (failClosed=false): {}", ex.getMessage());
                return null;
            }
        }

        private void writeJsonError(HttpServletResponse response, int status, String code, String message) throws IOException {
            response.setStatus(status);
            response.setHeader("Cache-Control", "no-store");
            if (status == 401) {
                response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            }
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getOutputStream(), Map.of(
                    "success", false,
                    "code", code,
                    "message", message
            ));
        }

        private static String sha256(String raw) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                return Base64.getEncoder().encodeToString(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
            } catch (Exception ex) {
                return String.valueOf(raw.hashCode());
            }
        }

        private record SessionActor(
                long tenantId,
                String tenantCode,
                boolean superAdmin,
                boolean serviceAccount,
                String clientId,
                String username,
                Set<String> subscribedApps) {
        }

        private record CachedSessionActor(SessionActor actor, long expiresAtMs) {
        }

        private static final class SessionVerificationFailure extends RuntimeException {
            private final int httpStatus;
            private final String code;

            SessionVerificationFailure(int httpStatus, String code, String message) {
                super(message);
                this.httpStatus = httpStatus;
                this.code = code;
            }
        }
    }
}
