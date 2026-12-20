package top.egon.cola.platform.tianxuan.starter.config;

import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import top.egon.cola.component.common.core.pojo.PageResultRecord;
import top.egon.cola.platform.tianquan.auth.starter.InMemoryTianquanSessionStore;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionRecordVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanCompiledScopeVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.platform.tianquan.jianshen.starter.web.Rbac3AuthorizationExceptionHandler;
import top.egon.cola.platform.tianxuan.adapter.agent.controller.AgentObservationController;
import top.egon.cola.platform.tianxuan.adapter.handler.OrganizationGlobalExceptionHandler;
import top.egon.cola.platform.tianxuan.application.agent.AgentObservationManage;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationDetailVO;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;

class AgentObservationSecurityTest {
    private static final String URL = "/api/v1/tianxuan/agent-observations";
    private static final String ISSUER = "https://tianquan.stellar.internal";
    private static final String MENU = "tianxuan.page.agent-observations";
    private static final String CONTENT = "tianxuan:agent:content";
    private static final String BODY = """
        {"schemaVersion":1,"eventId":"event","tenantId":"2","userId":"101","turnId":"turn","runId":"run","rootRunId":"run",
        "sequence":1,"occurredAt":"2026-12-20T00:00:00Z","agentKey":"agent","source":"CHAT","kind":"RUN","phase":"START","name":"agent","status":"RUNNING"}
        """;

    @Test
    void signedServiceAccessAndTenantBindingAndUserContentGate() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        var priv = (RSAPrivateKey) pair.getPrivate();
        var pub = (RSAPublicKey) pair.getPublic();
        Instant now = Instant.now();
        var properties = new TianquanAuthProperties();
        properties.setIssuer(ISSUER);
        var sessionStore = new InMemoryTianquanSessionStore();
        sessionStore.saveSession(2L, 101L, "web",
                new TianquanSessionRecordVO("sid-1", "at-1", null, 0L, "rt-1", null, 0L,
                        now.plusSeconds(900).toString(), now.plusSeconds(86400).toString(), now.toString(), "127.0.0.1",
                        "Test", "test1", "alice", false, 10L, 100L),
                86400L);
        var verifier = new TianquanJwtVerifier(properties, sessionStore, () -> Map.of("kid-1", pub), Clock.systemUTC());
        var currentScope = new AtomicReference<TianquanMeDataScopeVO>(actor(false));
        TianquanDataScopeProvider provider = (token, app) -> Optional.ofNullable(currentScope.get());
        var filter = new InternalOpsSecurityConfiguration.TianquanSessionBearerFilter(
                "http://127.0.0.1:1", 1L, new ObjectMapper(), verifier, provider);
        var manage = mock(AgentObservationManage.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<Rbac3AuthorizationExceptionHandler> errors = mock(ObjectProvider.class);
        var mvc = MockMvcBuilders.standaloneSetup(new AgentObservationController(manage))
                          .setControllerAdvice(new OrganizationGlobalExceptionHandler(errors))
                          .addFilters(filter)
                          .build();
        String valid = service(priv, now, "tianji-agent-m2m", "tianxuan", "tianxuan:agent:ingest", null);
        mvc.perform(post(URL + "/events")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + valid)
                            .header("X-Tenant-Id", "2")
                            .contentType("application/json")
                            .content(BODY))
                .andExpect(status().isNoContent());
        verify(manage).ingest(eq(2L), argThat(event -> event.eventId().equals("event")));
        mvc.perform(post(URL + "/events")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + valid)
                            .header("X-Tenant-Id", "3")
                            .contentType("application/json")
                            .content(BODY))
                .andExpect(status().isForbidden());
        for (String invalid : List.of(service(priv, now, "other", "tianxuan", "tianxuan:agent:ingest", null),
                     service(priv, now, "tianji-agent-m2m", "stellar-internal", "tianxuan:agent:ingest", null),
                     service(priv, now, "tianji-agent-m2m", "tianxuan", "unrelated", null),
                     service(priv, now, "tianji-agent-m2m", "tianxuan", "tianxuan:agent:ingest", 3L))) {
            mvc.perform(post(URL + "/events")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + invalid)
                                .header("X-Tenant-Id", "2")
                                .contentType("application/json")
                                .content(BODY))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(URL + "/runs").header(HttpHeaders.AUTHORIZATION, "Bearer " + valid))
                .andExpect(status().isForbidden());
        verify(manage, times(1)).ingest(anyLong(), any());
        var userClaims = new JWTClaimsSet.Builder()
                                 .issuer(ISSUER)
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
                                 .build();
        String user = sign(priv, userClaims);
        when(manage.listRuns(eq(2L), any(), any())).thenAnswer(invocation -> {
            top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery request =
                    invocation.getArgument(2);
            return PageResultRecord.success(List.of(), 0L, request.getPageNo(), request.getPageSize());
        });
        mvc.perform(get(URL + "/runs")
                            .param("pageSize", "10000")
                            .param("from", "2026-12-20T00:00:00Z")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.pageSize").value(10000));
        verify(manage).listRuns(eq(2L), any(),
                argThat(query
                        -> query.getPageSize() == 10000
                                && Instant.parse("2026-12-20T00:00:00Z").equals(query.getFrom())));
        mvc.perform(get(URL + "/runs").header(HttpHeaders.AUTHORIZATION, "Bearer " + user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.pageSize").value(50));
        mvc.perform(post(URL + "/events")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + user)
                            .header("X-Tenant-Id", "2")
                            .contentType("application/json")
                            .content(BODY))
                .andExpect(status().isForbidden());
        when(manage.detail(eq(2L), any(), any(), eq("run"))).thenAnswer(invocation -> {
            AgentObservationScopeVO granted = invocation.getArgument(2);
            return new AgentObservationDetailVO(null, List.of(), granted.permitsAnything(), false);
        });
        mvc.perform(get(URL + "/runs/run")
                            .param("includeContent", "true")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentIncluded").value(false));
        verify(manage).detail(eq(2L), argThat(scope -> !scope.all() && scope.userIds().contains("101")),
                argThat(scope -> !scope.permitsAnything()), eq("run"));
        currentScope.set(actor(true));
        mvc.perform(get(URL + "/runs/run")
                            .param("includeContent", "true")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentIncluded").value(true));
        mvc.perform(get(URL + "/runs/run")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + user)
                            .header("X-Tenant-Id", "3"))
                .andExpect(status().isForbidden());
        currentScope.set(null);
        mvc.perform(get(URL + "/runs/run").header(HttpHeaders.AUTHORIZATION, "Bearer " + user))
                .andExpect(status().isForbidden());
    }
    private static TianquanMeDataScopeVO actor(boolean content) {
        return new TianquanMeDataScopeVO(2L, "test1", false, false, 101L, null, "alice", "alice", 10L, 100L, List.of(),
                List.of(), List.of(), Set.of(), Set.of("tianxuan"), Set.of(MENU), content ? Set.of(CONTENT) : Set.of(),
                Map.of(MENU, TianquanCompiledScopeVO.selfScope()),
                content ? Map.of(CONTENT, TianquanCompiledScopeVO.selfScope()) : Map.of());
    }
    private static String service(RSAPrivateKey key, Instant now, String client, String audience, String scope,
            Long tenant) throws Exception {
        var claims = new JWTClaimsSet.Builder()
                             .issuer(ISSUER)
                             .subject(client)
                             .jwtID("m2m-" + UUID.randomUUID())
                             .audience(List.of(audience))
                             .issueTime(Date.from(now))
                             .expirationTime(Date.from(now.plusSeconds(900)))
                             .claim("sub_type", TianquanJwtVerifier.SUB_TYPE_CLIENT)
                             .claim("client_id", client)
                             .claim("scope", scope);
        if (tenant != null) {
            claims.claim("tid", tenant);
        }
        return sign(key, claims.build());
    }
    private static String sign(RSAPrivateKey key, JWTClaimsSet claims) throws Exception {
        var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("kid-1").type(new JOSEObjectType("at+jwt")).build(),
                claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
}
