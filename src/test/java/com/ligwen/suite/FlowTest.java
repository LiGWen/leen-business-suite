package com.ligwen.suite;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:flows;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
    "spring.datasource.username=${TEST_DB_USER:sa}","spring.datasource.password=${TEST_DB_PASSWORD:}","LEEN_DEMO_PASSWORD=isolated-test-only", "spring.ai.model.chat=none"})
@AutoConfigureMockMvc
class FlowTest {
    @Autowired Workflow flow;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @BeforeEach void reset() {
        String url=db.getDataSource() instanceof com.zaxxer.hikari.HikariDataSource ds? ds.getJdbcUrl():"";
        if (!url.startsWith("jdbc:h2:mem:") && !url.endsWith("/leen_ci_test")) throw new IllegalStateException("Use isolated test database");
        db.update("delete from event_log"); db.update("delete from document");
    }
    Row run(String actor,String action,Long id,int count) {
        return flow.execute(actor,new Command(action,id,"样例工厂","传动轴",count,BigDecimal.TEN));
    }
    Row work() {
        var lead=run("sales","lead",null,100);
        var order=run("sales","win",lead.id(),0);
        assertThatThrownBy(()->run("sales","win",lead.id(),0)).isInstanceOf(ResponseStatusException.class);
        var work=run("factory","plan",order.id(),0);
        return run("factory","start",work.id(),0);
    }
    Row first(String kind) { return flow.dashboard("admin").records().stream().filter(r->r.kind().equals(kind)).findFirst().orElseThrow(); }

    @Test void traceAndConserveQuantities() {
        Row work=work();
        Row batch=run("factory","report",work.id(),100);
        assertThatThrownBy(()->flow.execute("quality",new Command("inspect",batch.id(),null,"",98,null))).isInstanceOf(ResponseStatusException.class);
        assertThat(flow.dashboard("admin").metrics().get("passed")).isZero();
        run("quality","inspect",batch.id(),98);
        assertThat(first("reject").qty()).isEqualTo(2);
        assertThatThrownBy(()->run("warehouse","receive",first("reject").id(),0)).isInstanceOf(ResponseStatusException.class);
        run("quality","scrap",first("reject").id(),0);
        var lot=first("lot");
        assertThat(lot.parentId()).isEqualTo(batch.id());
        run("warehouse","receive",lot.id(),0);
        assertThatThrownBy(()->run("warehouse","ship",lot.id(),99)).isInstanceOf(ResponseStatusException.class);
        run("warehouse","ship",lot.id(),60);
        assertThat(flow.dashboard("viewer").metrics().get("stock")).isEqualTo(38L);
        run("warehouse","ship",lot.id(),38);
        assertThat(flow.dashboard("admin").metrics()).containsEntry("stock",0L).containsEntry("shipped",98L).containsEntry("rejected",2L);
        assertThat(first("lot").status()).isEqualTo("已发完");
        assertThat(flow.dashboard("factory").records()).noneMatch(r->r.title().equals("样例工厂"));
    }
    @Test void concurrentReportsCannotExceedPlan() throws Exception {
        Row work=work();
        var barrier=new CyclicBarrier(2);
        Callable<Boolean> task=()->{barrier.await(5,TimeUnit.SECONDS);try {run("factory","report",work.id(),60); return true;}
            catch(ResponseStatusException rejected){return false;}};
        try (var pool=Executors.newFixedThreadPool(2)) {
            var futures=pool.invokeAll(List.of(task,task));
            assertThat(List.of(futures.get(0).get(),futures.get(1).get())).containsExactlyInAnyOrder(true,false);
        }
        run("factory","report",work.id(),40);
        assertThat(first("work").status()).isEqualTo("已完工");
        assertThat(flow.dashboard("admin").metrics().get("produced")).isEqualTo(100L);
    }
    @Test void approvalPrivacyAndMaintenance() {
        var expense=run("manager","apply",null,0);
        assertThatThrownBy(()->run("manager","approve",expense.id(),0)).isInstanceOf(ResponseStatusException.class);
        assertThat(run("admin","deny",expense.id(),0).status()).isEqualTo("已驳回");
        var buy=run("office","purchase",null,30);
        assertThatThrownBy(()->run("office","arrive",buy.id(),0)).isInstanceOf(ResponseStatusException.class);
        run("manager","approve",buy.id(),0);
        run("office","arrive",buy.id(),0);
        run("office","leave",run("office","hire",null,0).id(),0);
        assertThat(flow.dashboard("viewer").records()).isEmpty();
        run("factory","fix",run("factory","repair",null,0).id(),0);
        assertThat(flow.dashboard("admin").metrics()).containsEntry("stock",0L).containsEntry("openRepairs",0L);
        assertThat(flow.dashboard("admin").audit()).hasSize(9);
    }
    @Test void sessionAndAuthorization() throws Exception {
        mvc.perform(get("/api/state")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/login")).andExpect(status().isForbidden());
        var session=(MockHttpSession)mvc.perform(post("/api/login").header("X-Leen","1").contentType("application/json")
            .content("{\"username\":\"viewer\",\"password\":\"isolated-test-only\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("viewer")).andReturn().getRequest().getSession(false);
        mvc.perform(post("/api/actions").session(session).header("X-Leen","1").contentType("application/json")
            .content("{\"action\":\"lead\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/ask").session(session).header("X-Leen","1").contentType("application/json")
            .content("{\"question\":\"当前库存？\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("local"));
        mvc.perform(post("/api/logout").session(session).header("X-Leen","1")).andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
    }
}
