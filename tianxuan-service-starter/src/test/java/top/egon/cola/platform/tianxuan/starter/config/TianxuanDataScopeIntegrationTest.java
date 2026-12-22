package top.egon.cola.platform.tianxuan.starter.config;

import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScope;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.slf4j.MDC;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.component.common.mybatis.business.EgonColaTenantIdProvider;
import top.egon.cola.component.common.mybatis.datascope.EgonColaDataScopeContext;
import top.egon.cola.component.common.mybatis.interceptor.EgonColaDataScopeInnerInterceptor;
import top.egon.cola.platform.tianquan.auth.starter.InMemoryTianquanSessionStore;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthAutoConfiguration;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionRecordVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanCompiledScopeVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.platform.tianquan.jianshen.starter.web.Rbac3AuthorizationExceptionHandler;
import top.egon.cola.platform.tianxuan.adapter.dtp.controller.TianxuanDtpController;
import top.egon.cola.platform.tianxuan.adapter.handler.OrganizationGlobalExceptionHandler;
import top.egon.cola.platform.tianxuan.adapter.k8s.controller.TianxuanK8sController;
import top.egon.cola.platform.tianxuan.adapter.logs.controller.TianxuanSystemLogController;
import top.egon.cola.platform.tianxuan.application.dtp.manage.DtpObservabilityManage;
import top.egon.cola.platform.tianxuan.application.k8s.manage.K8sObservabilityManage;
import top.egon.cola.platform.tianxuan.application.logs.manage.SystemLogObservabilityManage;
import top.egon.cola.platform.tianxuan.domain.dtp.entities.DtpPublishOutcome;
import top.egon.cola.platform.tianxuan.domain.dtp.service.DtpGovernanceDomainService;
import top.egon.cola.platform.tianxuan.domain.k8s.entities.K8sOperationOutcome;
import top.egon.cola.platform.tianxuan.domain.logs.entities.SystemLogFacetSnapshot;

import java.io.InputStream;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies unified Tianquan RBAC3 DataScope integration in Tianxuan:
 * <ul>
 *   <li>MP-SDJ {@link EgonColaDataScopeInnerInterceptor} SQL rewriting for {@code DtpAuditEventDAO} under DEPT_AND_SUB / SELF / ALL</li>
 *   <li>{@code @TianquanDataScope} AOP enforcement for {@code tianxuan:dtp:tune} (403/200), DTP audit menu, K8s actions, and System Logs</li>
 *   <li>{@link InternalOpsSecurityConfiguration.TianquanSessionBearerFilter} actor DataScope binding for USER_ACCESS &amp; SERVICE_ACCESS JWTs</li>
 * </ul>
 */
class TianxuanDataScopeIntegrationTest {

    @AfterEach
    void tearDown() {
        TianquanDataScopeContext.clear();
        EgonColaDataScopeContext.clear();
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void dtpAuditEventMapperSqlIsRewrittenForDeptAndSubSelfAndAll() throws Exception {
        Configuration configuration = new Configuration();
        ClassPathResource mapperResource = new ClassPathResource("mybatis/mapper/dtp/DtpAuditEventDAO.xml");
        try (InputStream is = mapperResource.getInputStream()) {
            new XMLMapperBuilder(is, configuration, mapperResource.getPath(), configuration.getSqlFragments()).parse();
        }
        MappedStatement countStmt = configuration.getMappedStatement(
                "top.egon.cola.platform.tianxuan.infrastructure.dtp.dao.DtpAuditEventDAO.countActivePage");
        MappedStatement selectStmt = configuration.getMappedStatement(
                "top.egon.cola.platform.tianxuan.infrastructure.dtp.dao.DtpAuditEventDAO.selectActivePage");

        EgonColaMybatisPlusProperties properties = new EgonColaMybatisPlusProperties();
        properties.getDataScope().setEnabled(true);
        properties.getDataScope().setRequireContext(false);
        EgonColaDataScopeInnerInterceptor interceptor = new EgonColaDataScopeInnerInterceptor(properties);

        MDC.put(EgonColaTenantIdProvider.DEFAULT_MDC_KEY, "2");
        Map<String, Object> params = new HashMap<>();
        params.put("appName", "order-service");
        params.put("instanceId", null);
        params.put("executorName", null);
        params.put("operator", null);
        params.put("offset", 0L);
        params.put("limit", 20);

        TianquanCompiledScopeVO deptAndSub = TianquanCompiledScopeVO.of("DEPT_AND_SUB", false, false, List.of(), List.of(100L, 101L));
        TianquanMeDataScopeVO actor = actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.dtp.audit", deptAndSub), Set.of());

        // 1. DEPT_AND_SUB -> appends dept_id IN (100, 101) OR create_user_id IN (...)
        try (var ignored = TianquanDataScopeContext.openScope(actor, deptAndSub, deptAndSub, "tianxuan.page.dtp.audit", "")) {
            BoundSql countSql = countStmt.getBoundSql(params);
            interceptor.beforeQuery(null, countStmt, params, null, null, countSql);
            assertThat(countSql.getSql()).contains("dept_id IN (100, 101)");
            assertThat(countSql.getSql()).contains("create_user_id IN");

            BoundSql selectSql = selectStmt.getBoundSql(params);
            interceptor.beforeQuery(null, selectStmt, params, null, null, selectSql);
            assertThat(selectSql.getSql()).contains("dept_id IN (100, 101)");
            assertThat(selectSql.getSql()).contains("create_user_id IN");
        }

        // 2. SELF -> restricts strictly to create_user_id IN (...) without dept_id/org_id
        TianquanCompiledScopeVO selfScope = TianquanCompiledScopeVO.selfScope();
        TianquanMeDataScopeVO bob = actorVo(2L, "test1", false, 102L, "bob", 10L, 101L,
                Map.of("tianxuan.page.dtp.audit", selfScope), Set.of());
        try (var ignored = TianquanDataScopeContext.openScope(bob, selfScope, selfScope, "tianxuan.page.dtp.audit", "")) {
            BoundSql selectSql = selectStmt.getBoundSql(params);
            interceptor.beforeQuery(null, selectStmt, params, null, null, selectSql);
            assertThat(selectSql.getSql()).doesNotContain("dept_id IN");
            assertThat(selectSql.getSql()).contains("create_user_id IN");
            assertThat(selectSql.getSql()).contains("'bob'");
            assertThat(selectSql.getSql()).contains("'user:bob'");
        }

        // 3. ALL -> SQL remains unmodified
        TianquanCompiledScopeVO allScope = TianquanCompiledScopeVO.allScope();
        try (var ignored = TianquanDataScopeContext.openScope(actor, allScope, allScope, "tianxuan.page.dtp.audit", "")) {
            BoundSql selectSql = selectStmt.getBoundSql(params);
            String before = selectSql.getSql();
            interceptor.beforeQuery(null, selectStmt, params, null, null, selectSql);
            assertThat(selectSql.getSql()).isEqualTo(before);
        }
    }

    @Test
    void enforcesTianxuanDtpTuneAndK8sAndLogs403And200WithHttpAdvice() throws Exception {
        DtpObservabilityManage dtpManage = Mockito.mock(DtpObservabilityManage.class);
        K8sObservabilityManage k8sManage = Mockito.mock(K8sObservabilityManage.class);
        SystemLogObservabilityManage logsManage = Mockito.mock(SystemLogObservabilityManage.class);

        AtomicReference<Set<Long>> observedAuditDeptIds = new AtomicReference<>(Set.of());
        when(dtpManage.resizeExecutor(any())).thenReturn(
                DtpPublishOutcome.builder().eventId("evt-resize").published(true).subscriberCount(1).targetInstances(1).build());
        when(dtpManage.updateVirtualLimit(any())).thenReturn(
                DtpPublishOutcome.builder().eventId("evt-vlimit").published(true).subscriberCount(1).targetInstances(1).build());
        when(dtpManage.queryAuditRecords(any())).thenAnswer(inv -> {
            var snap = EgonColaDataScopeContext.current();
            if (snap != null && !snap.unscoped()) {
                observedAuditDeptIds.set(snap.queryScope().getDeptIds());
            }
            return new DtpGovernanceDomainService.AuditPage(0L, 1, 20, List.of());
        });
        when(k8sManage.restartWorkload(any(), any(), any(), any())).thenReturn(
                K8sOperationOutcome.builder().success(true).operationType("K8S_ROLLOUT_RESTART").build());
        when(logsManage.getFacets(any(), any())).thenReturn(
                SystemLogFacetSnapshot.builder().lokiConnected(true).namespaces(List.of("ziwei-test")).build());

        TianquanAuthProperties authProps = new TianquanAuthProperties();
        authProps.getDataScope().setAppCode("tianxuan");
        AtomicReference<TianquanMeDataScopeVO> currentActor = new AtomicReference<>();
        TianquanDataScopeProvider stubProvider = (token, appCode) -> Optional.ofNullable(currentActor.get());

        var advisor = TianquanAuthAutoConfiguration.tianquanDataScopeAdvisor(
                staticProvider(stubProvider), staticProvider(authProps));

        TianxuanDtpController dtpController = proxyWith(new TianxuanDtpController(dtpManage), advisor);
        TianxuanK8sController k8sController = proxyWith(new TianxuanK8sController(k8sManage), advisor);
        TianxuanSystemLogController logController = proxyWith(new TianxuanSystemLogController(logsManage), advisor);

        // Even when legacy Rbac3AuthorizationExceptionHandler is present, TianquanDataScopeAccessDeniedException MUST return HTTP 403 (not 503)
        Rbac3AuthorizationExceptionHandler legacyHandler = Mockito.mock(Rbac3AuthorizationExceptionHandler.class);
        OrganizationGlobalExceptionHandler advice = new OrganizationGlobalExceptionHandler(staticProvider(legacyHandler));

        MockMvc mvc = MockMvcBuilders.standaloneSetup(dtpController, k8sController, logController)
                .setControllerAdvice(advice)
                .build();

        TianquanCompiledScopeVO deptAndSub = TianquanCompiledScopeVO.of("DEPT_AND_SUB", false, false, List.of(), List.of(100L, 101L));
        String resizePayload = """
                {"executorKind":"PLATFORM_THREAD_POOL","corePoolSize":4,"maximumPoolSize":16}
                """;
        String virtualLimitPayload = """
                {"concurrencyLimit":32}
                """;

        // 1. User has the registered dashboard page but NO tianxuan:dtp:tune -> 403 DATA_SCOPE_ACTION_FORBIDDEN
        currentActor.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.dashboard", deptAndSub), Set.of()));
        mvc.perform(post("/api/v1/tianxuan/dtp/apps/order-svc/instances/pod-1/executors/orderPool/resize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_dtp_ro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resizePayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DATA_SCOPE_ACTION_FORBIDDEN"));
        mvc.perform(post("/api/v1/tianxuan/dtp/apps/order-svc/instances/pod-1/executors/orderPool/virtual-limit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_dtp_ro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(virtualLimitPayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DATA_SCOPE_ACTION_FORBIDDEN"));

        // A tuning action cannot substitute for its registered owner page.
        currentActor.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.dtp.executors", deptAndSub), Set.of("tianxuan:dtp:tune")));
        mvc.perform(post("/api/v1/tianxuan/dtp/apps/order-svc/instances/pod-1/executors/orderPool/resize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_dtp_wrong_page")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resizePayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DATA_SCOPE_MENU_FORBIDDEN"));

        // 2. User WITH tianxuan:dtp:tune -> 200 OK
        currentActor.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.dashboard", deptAndSub), Set.of("tianxuan:dtp:tune")));
        mvc.perform(post("/api/v1/tianxuan/dtp/apps/order-svc/instances/pod-1/executors/orderPool/resize")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_dtp_tuner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resizePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value("evt-resize"));
        mvc.perform(post("/api/v1/tianxuan/dtp/apps/order-svc/instances/pod-1/executors/orderPool/virtual-limit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_dtp_tuner")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(virtualLimitPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value("evt-vlimit"));

        // 3. Audit events without menu -> 403; with menu -> 200 & MP-SDJ DataScope bound
        mvc.perform(get("/api/v1/tianxuan/dtp/audit-events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_dtp_tuner"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DATA_SCOPE_MENU_FORBIDDEN"));

        currentActor.set(actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.dtp.audit", deptAndSub), Set.of()));
        mvc.perform(get("/api/v1/tianxuan/dtp/audit-events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_dtp_audit"))
                .andExpect(status().isOk());
        assertThat(observedAuditDeptIds.get()).containsExactlyInAnyOrder(100L, 101L);

        // 4. K8s workload restart without tianxuan:k8s:workload:restart -> 403; logs without tianxuan.page.logs -> 403
        currentActor.set(actorVo(1L, "control", false, 201L, "ops", 1L, 10L,
                Map.of("tianxuan.page.k8s.workloads", TianquanCompiledScopeVO.allScope()), Set.of()));
        mvc.perform(post("/api/v1/tianxuan/k8s/workloads/ziwei-test/Deployment/tianshu-admin/restart")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_k8s_ro"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DATA_SCOPE_ACTION_FORBIDDEN"));

        mvc.perform(get("/api/v1/tianxuan/logs/facets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tq_k8s_ro"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DATA_SCOPE_MENU_FORBIDDEN"));
    }

    @Test
    void tuningActionsUseRegisteredDashboardPage() {
        var scopes = java.util.Arrays.stream(TianxuanDtpController.class.getDeclaredMethods())
                .map(method -> method.getAnnotation(TianquanDataScope.class))
                .filter(scope -> scope != null && "tianxuan:dtp:tune".equals(scope.action()))
                .toList();
        assertThat(scopes).hasSize(3).allSatisfy(scope -> {
            assertThat(scope.menu()).isEqualTo("tianxuan.page.dashboard");
            assertThat(scope.mode()).isEqualTo(TianquanDataScope.Mode.WRITE);
            assertThat(scope.fallbackMenus()).isEmpty();
        });
    }

    @Test
    void sessionBearerFilterBindsDataScopeForUserAndServiceAccessJwts() throws Exception {
        KeyPairGenerator kpGen = KeyPairGenerator.getInstance("RSA");
        kpGen.initialize(2048);
        KeyPair kp = kpGen.generateKeyPair();
        RSAPublicKey pub = (RSAPublicKey) kp.getPublic();
        RSAPrivateKey priv = (RSAPrivateKey) kp.getPrivate();

        TianquanAuthProperties props = new TianquanAuthProperties();
        props.setIssuer("https://tianquan.stellar.internal");
        InMemoryTianquanSessionStore sessionStore = new InMemoryTianquanSessionStore();
        TianquanJwtVerifier verifier = new TianquanJwtVerifier(
                props, sessionStore, () -> Map.of("kid-1", pub), Clock.systemUTC());

        Instant now = Instant.now();
        sessionStore.saveSession(2L, 101L, "web",
                new TianquanSessionRecordVO(
                        "sid-1", "at-1", null, 0L, "rt-1", null, 0L,
                        now.plusSeconds(900).toString(), now.plusSeconds(86400).toString(), now.toString(),
                        "127.0.0.1", "Test", "test1", "alice", false, 10L, 100L),
                86400L);

        SignedJWT userJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("kid-1").type(new JOSEObjectType("at+jwt")).build(),
                new JWTClaimsSet.Builder()
                        .issuer("https://tianquan.stellar.internal")
                        .subject("101")
                        .jwtID("at-1")
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plusSeconds(900)))
                        .claim("sub_type", "USER")
                        .claim("tid", 2L)
                        .claim("tcode", "test1")
                        .claim("ch", "web")
                        .claim("sid", "sid-1")
                        .claim("uname", "alice")
                        .claim("sa", false)
                        .build());
        userJwt.sign(new RSASSASigner(priv));

        TianquanMeDataScopeVO expectedUserDs = actorVo(2L, "test1", false, 101L, "alice", 10L, 100L,
                Map.of("tianxuan.page.dtp.audit", TianquanCompiledScopeVO.of("DEPT_AND_SUB", false, false, List.of(), List.of(100L, 101L))),
                Set.of("tianxuan:dtp:tune"));
        AtomicReference<String> requestedApp = new AtomicReference<>();
        TianquanDataScopeProvider stubProvider = (token, appCode) -> {
            requestedApp.set(appCode);
            return Optional.of(expectedUserDs);
        };

        var filter = new InternalOpsSecurityConfiguration.TianquanSessionBearerFilter(
                "http://127.0.0.1:18120", 1L, new ObjectMapper(), verifier, stubProvider);

        MockHttpServletRequest userReq = new MockHttpServletRequest("GET", "/api/v1/tianxuan/dtp/audit-events");
        userReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + userJwt.serialize());
        MockHttpServletResponse userRes = new MockHttpServletResponse();
        AtomicReference<TianquanMeDataScopeVO> seenUser = new AtomicReference<>();
        AtomicReference<String> seenDeptMdc = new AtomicReference<>();
        filter.doFilter(userReq, userRes, (req, res) -> {
            seenUser.set(TianquanDataScopeContext.currentActor());
            seenDeptMdc.set(MDC.get(TianquanDataScopeContext.MDC_DEPT_ID));
        });
        assertThat(userRes.getStatus()).isEqualTo(200);
        assertThat(requestedApp.get()).isEqualTo("tianxuan");
        assertThat(seenUser.get()).isEqualTo(expectedUserDs);
        assertThat(seenDeptMdc.get()).isEqualTo("100");
        assertThat(TianquanDataScopeContext.currentActor()).isNull();

        TianquanDataScopeProvider emptyProvider = (token, appCode) -> Optional.empty();
        var emptyScopeFilter = new InternalOpsSecurityConfiguration.TianquanSessionBearerFilter(
                "http://127.0.0.1:18120", 1L, new ObjectMapper(), verifier, emptyProvider);
        var emptyScopeReq = new MockHttpServletRequest("GET", "/api/v1/tianxuan/dtp/audit-events");
        emptyScopeReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + userJwt.serialize());
        var emptyScopeRes = new MockHttpServletResponse();
        AtomicReference<Boolean> reached = new AtomicReference<>(false);
        emptyScopeFilter.doFilter(emptyScopeReq, emptyScopeRes, (req, res) -> reached.set(true));
        assertThat(emptyScopeRes.getStatus()).isEqualTo(403);
        assertThat(reached.get()).isFalse();
        assertThat(TianquanDataScopeContext.currentActor()).isNull();

        var providerFactory = new org.springframework.beans.factory.support.StaticListableBeanFactory();
        var failOpenProps = new TianquanAuthProperties();
        failOpenProps.getDataScope().setFailClosed(false);
        providerFactory.addBean("provider", emptyProvider);
        providerFactory.addBean("properties", failOpenProps);
        var failOpenFilter = new InternalOpsSecurityConfiguration.TianquanSessionBearerFilter(
                "http://127.0.0.1:18120", 1L, new ObjectMapper(), verifier,
                providerFactory.getBeanProvider(TianquanDataScopeProvider.class),
                providerFactory.getBeanProvider(TianquanAuthProperties.class));
        failOpenFilter.doFilter(emptyScopeReq, new MockHttpServletResponse(), (req, res) -> reached.set(true));
        assertThat(reached.get()).isTrue();
        assertThat(TianquanDataScopeContext.currentActor()).isNull();

        // SERVICE_ACCESS M2M JWT -> binds serviceAll without HTTP callback
        SignedJWT serviceJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("kid-1").type(new JOSEObjectType("at+jwt")).build(),
                new JWTClaimsSet.Builder()
                        .issuer("https://tianquan.stellar.internal")
                        .subject("svc-tianshu")
                        .jwtID("m2m-1")
                        .audience(List.of("tianxuan"))
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plusSeconds(900)))
                        .claim("sub_type", TianquanJwtVerifier.SUB_TYPE_CLIENT)
                        .claim("client_id", "svc-tianshu")
                        .build());
        serviceJwt.sign(new RSASSASigner(priv));

        TianquanDataScopeProvider failingProvider = (token, appCode) -> {
            throw new AssertionError("SERVICE_ACCESS must bind serviceAll without calling TianquanDataScopeProvider");
        };
        var serviceFilter = new InternalOpsSecurityConfiguration.TianquanSessionBearerFilter(
                "http://127.0.0.1:18120", 1L, new ObjectMapper(), verifier, failingProvider);
        MockHttpServletRequest svcReq = new MockHttpServletRequest("GET", "/api/v1/tianxuan/dtp/overview");
        svcReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + serviceJwt.serialize());
        svcReq.addHeader(TianquanClientCredentialsClient.HEADER_TENANT_ID, "2");
        svcReq.addHeader(TianquanClientCredentialsClient.HEADER_TENANT_CODE, "test1");
        MockHttpServletResponse svcRes = new MockHttpServletResponse();
        AtomicReference<TianquanMeDataScopeVO> seenSvc = new AtomicReference<>();
        serviceFilter.doFilter(svcReq, svcRes, (req, res) -> seenSvc.set(TianquanDataScopeContext.currentActor()));

        assertThat(svcRes.getStatus()).isEqualTo(200);
        assertThat(seenSvc.get()).isNotNull();
        assertThat(seenSvc.get().serviceAccount()).isTrue();
        assertThat(seenSvc.get().superAdmin()).isTrue();
        assertThat(seenSvc.get().tenantId()).isEqualTo(2L);
        assertThat(seenSvc.get().tenantCode()).isEqualTo("test1");
        assertThat(TianquanDataScopeContext.currentActor()).isNull();
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxyWith(T target, org.springframework.aop.Advisor advisor) {
        ProxyFactory pf = new ProxyFactory(target);
        pf.setProxyTargetClass(true);
        pf.addAdvisor(advisor);
        return (T) pf.getProxy();
    }

    private static TianquanMeDataScopeVO actorVo(
            long tenantId,
            String tenantCode,
            boolean superAdmin,
            Long userId,
            String username,
            Long orgId,
            Long deptId,
            Map<String, TianquanCompiledScopeVO> menuScopes,
            Set<String> actionCodes
    ) {
        return new TianquanMeDataScopeVO(
                tenantId,
                tenantCode,
                superAdmin,
                false,
                userId,
                userId,
                username,
                username,
                orgId,
                deptId,
                List.of(),
                List.of(),
                List.of(),
                Set.of("DEPT_USER"),
                Set.of("tianxuan"),
                menuScopes.keySet(),
                actionCodes,
                menuScopes,
                Map.of()
        );
    }

    private static <T> ObjectProvider<T> staticProvider(T instance) {
        return new ObjectProvider<>() {
            @Override
            public T getObject() {
                return instance;
            }

            @Override
            public T getObject(Object... args) {
                return instance;
            }

            @Override
            public T getIfAvailable() {
                return instance;
            }

            @Override
            public T getIfUnique() {
                return instance;
            }
        };
    }
}
