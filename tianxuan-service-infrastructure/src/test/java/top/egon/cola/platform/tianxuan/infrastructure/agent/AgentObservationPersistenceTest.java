package top.egon.cola.platform.tianxuan.infrastructure.agent;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import top.egon.cola.platform.tianxuan.domain.agent.entities.*;
import top.egon.cola.platform.tianxuan.infrastructure.agent.dao.TianxuanAgentObservationEventsDAO;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class AgentObservationPersistenceTest {
    @Test
    void realMapperQueriesSeparateTenantOwnerAndContentWithOutOfOrderEvents() throws Exception {
        JdbcDataSource source=new JdbcDataSource();
        source.setURL("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;NON_KEYWORDS=SEQUENCE;DB_CLOSE_DELAY=-1");
        try(Connection conn=source.getConnection(); var stmt=conn.createStatement()) {
            String sql=new ClassPathResource("db/egon-mp/V20261220_001__init_agent_observation_events.sql").getContentAsString(StandardCharsets.UTF_8);
            String create=sql.substring(sql.indexOf("CREATE TABLE"),sql.indexOf(");",sql.indexOf("CREATE TABLE"))+2);
            stmt.execute(create.replace("timestamptz(6)","timestamp(6) with time zone"));
            stmt.execute("CREATE UNIQUE INDEX uq_test ON tianxuan_agent_observation_events(tenant_id,event_id)");
            insert(conn,1,2,"10","end","r","r",3,"RUN","END","agent","COMPLETED",10,100L);
            insert(conn,2,2,"10","model","r","r",2,"MODEL","END","m","SUCCEEDED",10,5L);
            insert(conn,3,2,"10","start","r","r",1,"RUN","START","agent","RUNNING",0,null);
            insert(conn,4,2,"20","child","child","r",1,"SANDBOX","END","code","FAILED",0,5L);
            insert(conn,5,3,"10","end","r","r",3,"RUN","END","agent","FAILED",0,5L);
            assertThatThrownBy(()->insert(conn,6,2,"10","end","r","r",3,"RUN","END","agent","COMPLETED",0,5L)).isInstanceOf(SQLException.class);
        }
        Configuration configuration = new Configuration(new Environment("h2",new JdbcTransactionFactory(),source));
        configuration.setMapUnderscoreToCamelCase(true);
        var resource=new ClassPathResource("mybatis/mapper/agent/TianxuanAgentObservationEventsDAO.xml");
        try(var input=resource.getInputStream()) {new XMLMapperBuilder(input,configuration,resource.getPath(),configuration.getSqlFragments()).parse();}
        var factory=new SqlSessionFactoryBuilder().build(configuration);
        try(var session=factory.openSession()) {
            var mapper=session.getMapper(TianxuanAgentObservationEventsDAO.class);
            AgentObservationScopeVO own = new AgentObservationScopeVO(false,List.of("10"),List.of(),List.of());
            var all=AgentObservationScopeVO.unrestricted();
            var q=AgentObservationQuery.builder().kind("MODEL").build();
            assertThat(mapper.findEventDigest(2,"end")).isEqualTo("digest");
            assertThat(mapper.countRuns(2,own,q)).isEqualTo(1);
            var run=mapper.selectRuns(2,own,q,50,0).getFirst();
            assertThat(run.status()).isEqualTo("COMPLETED");
            assertThat(run.eventCount()).isEqualTo(3);
            assertThat(run.totalTokens()).isEqualTo(10); // RUN aggregate tokens never count twice
            assertThat(run.modelCalls()).isEqualTo(1);
            assertThat(mapper.summarizeRuns(2,own,q).totalRuns()).isEqualTo(1);
            assertThat(mapper.summarizeModels(2,own,q)).singleElement().satisfies(b->assertThat(b.name()).isEqualTo("m"));
            assertThat(mapper.summarizeTools(2,all,AgentObservationQuery.builder().build())).singleElement().satisfies(b->assertThat(b.failedCalls()).isEqualTo(1));
            assertThat(mapper.selectRootEvents(2,own,AgentObservationScopeVO.none(),"r",10)).hasSize(3).allMatch(row->row.getContent()==null);
            assertThat(mapper.selectRootEvents(2,all,own,"r",10)).hasSize(4).filteredOn(row->row.getContent()!=null).hasSize(3);
            assertThat(mapper.countRuns(3,own,AgentObservationQuery.builder().status("COMPLETED").build())).isZero();
            assertThat(mapper.countRuns(2,AgentObservationScopeVO.none(),q)).isZero();
        } finally { try(Connection conn=source.getConnection();var stmt=conn.createStatement()){stmt.execute("DROP ALL OBJECTS");} }
    }
    private static void insert(Connection conn,long id,long tenant,String user,String event,String run,String root,long sequence,
            String kind,String phase,String name,String status,long tokens,Long duration) throws SQLException {
        try(var ps=conn.prepareStatement("""
            INSERT INTO tianxuan_agent_observation_events(id,tenant_id,org_id,dept_id,create_user_id,create_time,update_user_id,update_time,
                event_id,schema_version,user_id,turn_id,run_id,root_run_id,sequence,occurred_at,agent_key,source,kind,phase,name,status,model,total_tokens,duration_ms,content,digest)
            VALUES (?,?,1,1,'client:tianji-agent-m2m',CURRENT_TIMESTAMP,'client:tianji-agent-m2m',CURRENT_TIMESTAMP,?,1,?,'turn',?,?,?,?,'agent','CHAT',?,?,?,?,?,?,?,'{\"userInput\":\"hello\"}','digest')
            """)) {
            int idx=1;
            ps.setLong(idx++,id);ps.setLong(idx++,tenant);ps.setString(idx++,event);ps.setString(idx++,user);ps.setString(idx++,run);ps.setString(idx++,root);
            ps.setLong(idx++,sequence);ps.setObject(idx++,OffsetDateTime.parse("2026-12-20T00:00:00Z").plusSeconds(sequence));
            ps.setString(idx++,kind);ps.setString(idx++,phase);ps.setString(idx++,name);ps.setString(idx++,status);
            ps.setString(idx++,"MODEL".equals(kind)?name:null);ps.setLong(idx++,tokens);ps.setObject(idx,duration);ps.executeUpdate();
        }
    }
}
