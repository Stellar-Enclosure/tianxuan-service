package top.egon.cola.platform.tianxuan.infrastructure.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationQuery;
import top.egon.cola.platform.tianxuan.domain.agent.entities.AgentObservationScopeVO;
import top.egon.cola.platform.tianxuan.infrastructure.agent.dao.TianxuanAgentObservationEventsDAO;

class AgentObservationPersistenceTest {
    @Test
    void realMapperQueriesSeparateTenantOwnerAndContentWithOutOfOrderEvents() throws Exception {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;NON_KEYWORDS=SEQUENCE;DB_CLOSE_DELAY=-1");
        try (Connection conn = source.getConnection(); var stmt = conn.createStatement()) {
            String sql = new ClassPathResource("db/egon-mp/V20261220_001__init_agent_observation_events.sql")
                                 .getContentAsString(StandardCharsets.UTF_8);
            String create =
                    sql.substring(sql.indexOf("CREATE TABLE"), sql.indexOf(");", sql.indexOf("CREATE TABLE")) + 2);
            stmt.execute(create.replace("timestamptz(6)", "timestamp(6) with time zone"));
            stmt.execute("ALTER TABLE tianxuan_agent_observation_events ADD COLUMN ttft_ms bigint");
            stmt.execute("ALTER TABLE tianxuan_agent_observation_events ADD COLUMN step_index integer");
            stmt.execute("CREATE UNIQUE INDEX uq_test ON tianxuan_agent_observation_events(tenant_id,event_id)");
            insert(conn, 1, 2, "10", "end", "r", "r", 3, "RUN", "END", "agent", "COMPLETED", 10, 100L);
            insert(conn, 2, 2, "10", "model", "r", "r", 2, "MODEL", "END", "m", "SUCCEEDED", 10, 5L);
            stmt.execute("UPDATE tianxuan_agent_observation_events SET ttft_ms = 240, step_index = 1 WHERE id = 2");
            insert(conn, 3, 2, "10", "start", "r", "r", 1, "RUN", "START", "agent", "RUNNING", 0, null);
            insert(conn, 12, 2, "10", "guard-hit", "r", "r", 4, "GUARD", "POINT", "tool_argument_guard", "REJECTED", 0, null);
            insert(conn, 13, 2, "10", "cb-hit", "r", "r", 5, "CIRCUIT_BREAKER", "POINT", "autocompact_circuit_breaker", "REJECTED", 0, null);
            insert(conn, 14, 2, "10", "fb-up", "r", "r", 6, "FEEDBACK", "POINT", "user_feedback_up", "SUCCEEDED", 0, null);
            insert(conn, 4, 2, "20", "child", "child", "r", 1, "SANDBOX", "END", "code", "FAILED", 0, 5L);
            insert(conn, 5, 3, "10", "end", "r", "r", 3, "RUN", "END", "agent", "FAILED", 0, 5L);
            insert(conn, 7, 2, "10", "second-end", "r2", "r2", 4, "RUN", "END", "agent", "FAILED", 0, 500L);
            insert(conn, 8, 2, "10", "suspended", "r3", "r3", 2, "RUN", "POINT", "agent", "SUSPENDED", 0, null);
            insert(conn, 9, 2, "10", "resumed", "r3", "r3", 3, "RUN", "POINT", "agent", "RUNNING", 0, null);
            insert(conn, 10, 2, "10", "early-start", "r3", "r3", 1, "RUN", "START", "agent", "RUNNING", 0, null);
            insert(conn, 11, 2, "10", "deleted", "r4", "r4", 1, "RUN", "START", "agent", "RUNNING", 0, null);
            stmt.execute("UPDATE tianxuan_agent_observation_events SET deleted_at = CURRENT_TIMESTAMP WHERE id = 11");
            assertThatThrownBy(
                    () -> insert(conn, 6, 2, "10", "end", "r", "r", 3, "RUN", "END", "agent", "COMPLETED", 0, 5L))
                    .isInstanceOf(SQLException.class);
        }
        Configuration configuration = new Configuration(new Environment("h2", new JdbcTransactionFactory(), source));
        configuration.setMapUnderscoreToCamelCase(true);
        var resource = new ClassPathResource("mybatis/mapper/agent/TianxuanAgentObservationEventsDAO.xml");
        try (var input = resource.getInputStream()) {
            new XMLMapperBuilder(input, configuration, resource.getPath(), configuration.getSqlFragments()).parse();
        }
        var factory = new SqlSessionFactoryBuilder().build(configuration);
        try (var session = factory.openSession()) {
            var mapper = session.getMapper(TianxuanAgentObservationEventsDAO.class);
            AgentObservationScopeVO own = new AgentObservationScopeVO(false, List.of("10"), List.of(), List.of());
            var all = AgentObservationScopeVO.unrestricted();
            var q = AgentObservationQuery.builder().kind("MODEL").build();
            assertThat(mapper.findEventDigest(2, "end")).isEqualTo("digest");
            assertThat(mapper.findEventDigest(2, "deleted")).isNull();
            assertThat(mapper.countRuns(2, own, q)).isEqualTo(1);
            var run = mapper.selectRuns(2, own, q, 50, 0).getFirst();
            assertThat(run.status()).isEqualTo("COMPLETED");
            assertThat(run.eventCount()).isEqualTo(6);
            assertThat(run.totalTokens()).isEqualTo(10); // RUN aggregate tokens never count twice
            assertThat(run.modelCalls()).isEqualTo(1);
            assertThat(run.avgTtftMs()).isEqualTo(240L);
            assertThat(run.guardBlockedCalls()).isEqualTo(1L);
            assertThat(run.circuitBreakerTrips()).isEqualTo(1L);
            assertThat(run.positiveFeedbacks()).isEqualTo(1L);
            assertThat(mapper.summarizeRuns(2, own, q).totalRuns()).isEqualTo(1);
            var totals = mapper.summarizeRuns(2, own, AgentObservationQuery.builder().build());
            assertThat(totals.p95DurationMs()).isEqualTo(480L);
            assertThat(totals.p95TtftMs()).isEqualTo(240L);
            assertThat(totals.guardBlockedCalls()).isEqualTo(1L);
            assertThat(totals.circuitBreakerTrips()).isEqualTo(1L);
            assertThat(totals.positiveFeedbacks()).isEqualTo(1L);
            assertThat(totals.costUsd()).isNull();
            assertThat(mapper.summarizeGuards(2, own, AgentObservationQuery.builder().build())).hasSize(2);
            assertThat(mapper.selectRuns(2, own, AgentObservationQuery.builder().runId("r3").build(), 1, 0)
                               .getFirst()
                               .status())
                    .isEqualTo("RUNNING");
            assertThat(mapper.selectRuns(2, own, AgentObservationQuery.builder().runId("r").build(), 10000, 0)
                               .getFirst()
                               .status())
                    .isEqualTo("COMPLETED");
            assertThat(mapper.summarizeModels(2, own, q))
                    .singleElement()
                    .satisfies(b -> assertThat(b.name()).isEqualTo("m"));
            assertThat(mapper.summarizeTools(2, all, AgentObservationQuery.builder().build()))
                    .singleElement()
                    .satisfies(b -> assertThat(b.failedCalls()).isEqualTo(1));
            assertThat(mapper.selectRootEvents(2, own, AgentObservationScopeVO.none(), "r", 10))
                    .hasSize(6)
                    .allSatisfy(row -> {
                        assertThat(row.getContent()).isNull();
                        assertThat(row.getDigest()).isEqualTo("digest");
                    });
            assertThat(mapper.selectRootEvents(2, all, own, "r", 10))
                    .hasSize(7)
                    .filteredOn(row -> row.getContent() != null)
                    .hasSize(6);
            assertThat(mapper.countRuns(3, own, AgentObservationQuery.builder().status("COMPLETED").build())).isZero();
            assertThat(mapper.countRuns(2, AgentObservationScopeVO.none(), q)).isZero();
        } finally {
            try (Connection conn = source.getConnection(); var stmt = conn.createStatement()) {
                stmt.execute("DROP ALL OBJECTS");
            }
        }
    }
    private static void insert(Connection conn, long id, long tenant, String user, String event, String run,
            String root, long sequence, String kind, String phase, String name, String status, long tokens,
            Long duration) throws SQLException {
        try (var ps = conn.prepareStatement("""
            INSERT INTO tianxuan_agent_observation_events(id,tenant_id,org_id,dept_id,create_user_id,create_time,update_user_id,update_time,
                event_id,schema_version,user_id,turn_id,run_id,root_run_id,sequence,occurred_at,agent_key,source,kind,phase,name,status,model,total_tokens,duration_ms,content,digest)
            VALUES (?,?,1,1,'client:tianji-agent-m2m',CURRENT_TIMESTAMP,'client:tianji-agent-m2m',CURRENT_TIMESTAMP,?,1,?,'turn',?,?,?,?,'agent','CHAT',?,?,?,?,?,?,?,'{\"userInput\":\"hello\"}','digest')
            """)) {
            int idx = 1;
            ps.setLong(idx++, id);
            ps.setLong(idx++, tenant);
            ps.setString(idx++, event);
            ps.setString(idx++, user);
            ps.setString(idx++, run);
            ps.setString(idx++, root);
            ps.setLong(idx++, sequence);
            ps.setObject(idx++, OffsetDateTime.parse("2026-12-20T00:00:00Z").plusSeconds(sequence));
            ps.setString(idx++, kind);
            ps.setString(idx++, phase);
            ps.setString(idx++, name);
            ps.setString(idx++, status);
            ps.setString(idx++, "MODEL".equals(kind) ? name : null);
            ps.setLong(idx++, tokens);
            ps.setObject(idx, duration);
            ps.executeUpdate();
        }
    }
}
