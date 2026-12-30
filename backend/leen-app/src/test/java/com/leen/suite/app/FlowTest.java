package com.leen.suite.app;

import static com.leen.suite.app.TestSql.sql;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.leen.suite.ai.AssistantController;
import com.leen.suite.finance.Finance;
import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.kernel.BusinessException;
import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Row;
import com.leen.suite.manufacturing.MaterialBalance;
import com.leen.suite.reporting.*;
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

@SpringBootTest(
    properties = {
        "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:flows;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${TEST_DB_USER:sa}",
        "spring.datasource.password=${TEST_DB_PASSWORD:}",
        "LEEN_DEMO_PASSWORD=isolated-test-only",
        "spring.ai.model.chat=none",
    }
)
@AutoConfigureMockMvc
class FlowTest {

    @Autowired
    Workflow flow;

    @Autowired
    DashboardQuery query;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate db;

    @BeforeEach
    void reset() {
        String url = db.getDataSource() instanceof com.zaxxer.hikari.HikariDataSource ds ? ds.getJdbcUrl() : "";
        if (!url.startsWith("jdbc:h2:mem:") && !url.endsWith("/leen_ci_test")) throw new IllegalStateException(
            "Use isolated test database"
        );
        db.update(sql("test/clear-events"));
        db.update(sql("test/clear-documents"));
        db.update(sql("test/clear-customers"));
    }

    Row run(String actor, String action, Long id, int count) {
        return flow.execute(actor, new Command(action, id, "样例工厂", "传动轴", count, BigDecimal.TEN));
    }

    Row work() {
        var lead = run("sales", "lead", null, 100);
        var order = run("sales", "win", lead.id(), 0);
        assertThatThrownBy(() -> run("sales", "win", lead.id(), 0)).isInstanceOf(BusinessException.class);
        var work = run("factory", "plan", order.id(), 0);
        return run("factory", "start", work.id(), 0);
    }

    Row first(String kind) {
        return query
            .read("admin")
            .records()
            .stream()
            .filter(r -> r.kind().equals(kind))
            .findFirst()
            .orElseThrow();
    }

    @Test
    void registeredWritesMatchThePermissionsOfAllRoles(@Autowired ActionRegistry registry) {
        // 问数与客服有独立的只读端点，不能混入写动作。
        var writes = new java.util.TreeSet<String>();
        AccessPolicy.ROLES.forEach(role -> writes.addAll(AccessPolicy.actions(role)));
        writes.removeAll(List.of("ask", "support"));
        assertThat(registry.names()).containsExactlyInAnyOrderElementsOf(writes);
    }

    @Test
    void mapperWritesShareTheWorkflowTransaction(
        @Autowired org.springframework.transaction.PlatformTransactionManager manager
    ) {
        var tx = new org.springframework.transaction.support.TransactionTemplate(manager);
        tx.executeWithoutResult(status -> {
            var quote = run("sales", "lead", null, 3);
            assertThat(quote.id()).isPositive();
            assertThat(db.queryForObject(sql("test/customer-count"), Integer.class)).isOne();
            assertThat(db.queryForObject(sql("test/opportunity-count"), Integer.class)).isOne();
            assertThat(query.read("admin").audit()).hasSize(1);
            status.setRollbackOnly();
        });
        assertThat(db.queryForObject(sql("test/customer-count"), Integer.class)).isZero();
        assertThat(db.queryForObject(sql("test/opportunity-count"), Integer.class)).isZero();
        var state = query.read("admin");
        assertThat(state.records()).isEmpty();
        assertThat(state.audit()).isEmpty();
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void rejectsUnconditionalMapperWrites(@Autowired org.mybatis.spring.SqlSessionTemplate session) {
        // 只在上述隔离测试库、回滚事务中通过真实 MyBatis 拦截链验证。
        String mapper = "com.leen.suite.app.persistence.DocumentMapper.";
        var change = com.baomidou.mybatisplus.core.toolkit.Wrappers.update().set("status", "不应执行");
        assertThatThrownBy(() -> session.update(mapper + "update", java.util.Map.of("ew", change)))
            .hasRootCauseInstanceOf(com.baomidou.mybatisplus.core.exceptions.MybatisPlusException.class)
            .hasStackTraceContaining("Prohibition of table update operation");
        assertThatThrownBy(() ->
            session.delete(
                mapper + "delete",
                java.util.Map.of("ew", com.baomidou.mybatisplus.core.toolkit.Wrappers.emptyWrapper())
            )
        )
            .hasRootCauseInstanceOf(com.baomidou.mybatisplus.core.exceptions.MybatisPlusException.class)
            .hasStackTraceContaining("Prohibition of full table deletion");
    }

    @Test
    void allCustomMapperMethodsAreBound(@Autowired org.apache.ibatis.session.SqlSessionFactory factory) {
        var config = factory.getConfiguration();
        assertThat(config.getLocalCacheScope()).isEqualTo(org.apache.ibatis.session.LocalCacheScope.STATEMENT);
        assertThat(config.isCacheEnabled()).isFalse();
        var mappers = config.getMapperRegistry().getMappers();
        assertThat(mappers).isNotEmpty();
        for (Class<?> mapper : mappers) {
            if (!mapper.getName().startsWith("com.leen.suite.")) continue;
            if (com.baomidou.mybatisplus.core.mapper.BaseMapper.class.isAssignableFrom(mapper)) {
                assertThat(config.hasStatement(mapper.getName() + ".insert"))
                    .as(mapper.getName())
                    .isTrue();
            }
            for (var method : mapper.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isAbstract(method.getModifiers())) continue;
                var id = mapper.getName() + "." + method.getName();
                assertThat(config.hasStatement(id)).as(id).isTrue();
            }
        }
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void duplicateCustomerInsertLeavesTransactionUsable(@Autowired org.mybatis.spring.SqlSessionTemplate session) {
        // 不依赖线程调度，强制走同一唯一键的冲突分支，并验证后续商机写入仍在可用事务中。
        var statement = "com.leen.suite.crm.infrastructure.CustomerMapper.insertIfAbsent";
        var key = new java.util.HashMap<String, Object>();
        key.put("accountOwner", "sales");
        key.put("customerName", "样例工厂");
        assertThat(session.insert(statement, key)).isOne();
        assertThat(key.get("id")).isNotNull();
        assertThat(session.insert(statement, key)).isZero();
        run("sales", "lead", null, 3);
        assertThat(db.queryForObject(sql("test/customer-count"), Integer.class)).isOne();
        assertThat(db.queryForObject(sql("test/opportunity-count"), Integer.class)).isOne();
    }

    @Test
    void parallelFirstQuotesReuseOneCustomer() throws Exception {
        // 每轮使用新客户，确保测到首次建档竞争，而非反复命中已有档案。
        int rounds = 20;
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < rounds; i++) {
                var start = new CyclicBarrier(2);
                var customer = "并发样例工厂-" + i;
                Callable<Row> quote = () -> {
                    start.await(5, TimeUnit.SECONDS);
                    return command("sales", "lead", null, customer, "传动轴", 3, "10");
                };
                var one = pool.submit(quote);
                var two = pool.submit(quote);
                assertThat(one.get(10, TimeUnit.SECONDS).id()).isNotEqualTo(two.get(10, TimeUnit.SECONDS).id());
            }
        }
        assertThat(db.queryForObject(sql("test/customer-count"), Integer.class)).isEqualTo(rounds);
        assertThat(db.queryForObject(sql("test/opportunity-count"), Integer.class)).isEqualTo(2 * rounds);
    }

    @Test
    void inventoryLedgerTracksOnlyActualMovementsAndSeparatesSameNamedProducts(
        @Autowired com.leen.suite.manufacturing.repository.StockLedger ledger
    ) {
        var product = command("factory", "product", null, "AX-07", "试制", 0, "0");
        var part = command("factory", "component", product.id(), "AX-07", "同名原料", 2, "0");
        run("factory", "publish", product.id(), 0);
        var raw = deliver(part, 10);
        assertThat(ledger.recent("", 0, 10)).isEmpty();
        run("warehouse", "receiveRaw", raw.id(), 0);
        var lead = command("sales", "lead", null, "客户", "AX-07", 4, "100");
        var order = run("sales", "win", lead.id(), 0);
        var work = run("factory", "plan", order.id(), 0);
        assertThat(ledger.availableRaw("AX-07")).isEqualTo(2);
        assertThat(ledger.recent("ax-07", 0, 10)).hasSize(1);
        run("warehouse", "issue", work.id(), 0);
        assertThat(ledger.availableRaw("AX-07")).isEqualTo(2);
        run("factory", "start", work.id(), 0);
        var batch = run("factory", "report", work.id(), 4);
        run("quality", "inspect", batch.id(), 4);
        var lot = first("lot");
        run("warehouse", "receive", lot.id(), 0);
        run("warehouse", "ship", lot.id(), 3);
        assertThatThrownBy(() -> run("warehouse", "ship", lot.id(), 2)).isInstanceOf(BusinessException.class);
        assertThat(ledger.recent("", 0, 10))
            .extracting(m -> m.delta())
            .containsExactly(-3, 4, -8, 10);
        assertThat(ledger.recent("", 1, 2))
            .extracting(m -> m.delta())
            .containsExactly(4, -8);
        assertThat(ledger.recent("", 0, 10)).allMatch(m -> "warehouse".equals(m.actor()) && m.at() != null);
        assertThat(ledger.availableRaw(lot.title())).isEqualTo(2);
        assertThat(stock("AX-07").onHand()).isEqualTo(2);
        assertThat(query.read("warehouse").metrics()).containsEntry("stock", 1L);
        assertThat(db.queryForObject(sql("test/sum-header-qty"), Long.class)).isZero();
        assertThat(db.queryForObject(sql("test/planned-units"), Integer.class, order.id())).isEqualTo(4);
    }

    @Test
    void traceAndConserveQuantities() {
        Row work = work();
        Row batch = run("factory", "report", work.id(), 100);
        assertThatThrownBy(() ->
            flow.execute("quality", new Command("inspect", batch.id(), null, "", 98, null))
        ).isInstanceOf(BusinessException.class);
        assertThat(query.read("admin").metrics().get("passed")).isZero();
        run("quality", "inspect", batch.id(), 98);
        assertThat(first("reject").qty()).isEqualTo(2);
        assertThatThrownBy(() -> run("warehouse", "receive", first("reject").id(), 0)).isInstanceOf(
            BusinessException.class
        );
        run("quality", "scrap", first("reject").id(), 0);
        var lot = first("lot");
        assertThat(lot.parentId()).isEqualTo(batch.id());
        run("warehouse", "receive", lot.id(), 0);
        assertThatThrownBy(() -> run("warehouse", "ship", lot.id(), 99)).isInstanceOf(BusinessException.class);
        run("warehouse", "ship", lot.id(), 60);
        assertThat(query.read("viewer").metrics().get("stock")).isEqualTo(38L);
        run("warehouse", "ship", lot.id(), 38);
        assertThat(query.read("admin").metrics())
            .containsEntry("stock", 0L)
            .containsEntry("shipped", 98L)
            .containsEntry("rejected", 2L);
        assertThat(first("lot").status()).isEqualTo("已发完");
        assertThat(query.read("factory").records()).noneMatch(r -> r.title().equals("样例工厂"));
    }

    @Test
    void concurrentReportsCannotExceedPlan() throws Exception {
        Row work = work();
        var barrier = new CyclicBarrier(2);
        Callable<Boolean> task = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            try {
                run("factory", "report", work.id(), 60);
                return true;
            } catch (BusinessException rejected) {
                return false;
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = pool.invokeAll(List.of(task, task));
            assertThat(List.of(futures.get(0).get(), futures.get(1).get())).containsExactlyInAnyOrder(true, false);
        }
        run("factory", "report", work.id(), 40);
        assertThat(first("work").status()).isEqualTo("已完工");
        assertThat(query.read("admin").metrics().get("produced")).isEqualTo(100L);
    }

    @Test
    void approvalPrivacyAndMaintenance() {
        var expense = run("manager", "apply", null, 0);
        assertThatThrownBy(() -> run("manager", "approve", expense.id(), 0)).isInstanceOf(BusinessException.class);
        assertThat(run("admin", "deny", expense.id(), 0).status()).isEqualTo("已驳回");
        var buy = run("office", "purchase", null, 30);
        assertThatThrownBy(() -> run("office", "arrive", buy.id(), 0)).isInstanceOf(BusinessException.class);
        run("manager", "approve", buy.id(), 0);
        run("office", "arrive", buy.id(), 0);
        run("office", "leave", run("office", "hire", null, 0).id(), 0);
        assertThat(query.read("viewer").records()).isEmpty();
        run("factory", "fix", run("factory", "repair", null, 0).id(), 0);
        assertThat(query.read("admin").metrics()).containsEntry("stock", 0L).containsEntry("openRepairs", 0L);
        assertThat(query.read("admin").audit()).hasSize(9);
    }

    Row command(String actor, String action, Long id, String title, String note, int qty, String amount) {
        return flow.execute(actor, new Command(action, id, title, note, qty, new BigDecimal(amount)));
    }

    Row fulfill(Row work, int count, int passed) {
        Row batch = run("factory", "report", work.id(), count);
        run("quality", "inspect", batch.id(), passed);
        Row lot = first("lot");
        run("warehouse", "receive", lot.id(), 0);
        Row shipment = run("warehouse", "ship", lot.id(), passed);
        Row freight = run("warehouse", "dispatch", shipment.id(), 0);
        assertThatThrownBy(() -> run("warehouse", "dispatch", shipment.id(), 0)).isInstanceOf(BusinessException.class);
        return run("warehouse", "sign", freight.id(), 0);
    }

    @Test
    void replaceOnceAndSettleOnlyAfterCompleteDelivery() {
        Row original = work();
        Long order = original.parentId();
        fulfill(original, 100, 98);
        assertThatThrownBy(() -> run("sales", "closeOrder", order, 0)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> run("manager", "collect", order, 0)).isInstanceOf(BusinessException.class);
        Row scrap = run("quality", "scrap", first("reject").id(), 0);
        Row replacement = run("factory", "replace", scrap.id(), 0);
        assertThat(replacement.qty()).isEqualTo(2);
        assertThat(replacement.parentId()).isEqualTo(order);
        assertThatThrownBy(() -> run("factory", "replace", scrap.id(), 0)).isInstanceOf(BusinessException.class);
        fulfill(run("factory", "start", replacement.id(), 0), 2, 2);
        run("sales", "closeOrder", order, 0);
        command("manager", "collect", order, "", "凭据A", 0, "2.51");
        assertThatThrownBy(() -> command("manager", "collect", order, "", "超收", 0, "7.50")).isInstanceOf(
            BusinessException.class
        );
        command("manager", "collect", order, "", "凭据B", 0, "7.49");
        assertThat(query.read("manager").metrics())
            .containsEntry("produced", 102L)
            .containsEntry("signed", 100L)
            .containsEntry("closed", 1L)
            .containsEntry("shortfall", 0L)
            .containsEntry("receipts", 2L);
        assertThat(query.read("viewer").records()).noneMatch(r -> r.kind().equals("receipt"));
    }

    @Test
    void concurrentPaymentsStayWithinBalance() throws Exception {
        Row purchase = run("office", "purchase", null, 10);
        assertThatThrownBy(() -> run("office", "pay", purchase.id(), 0)).isInstanceOf(BusinessException.class);
        run("manager", "approve", purchase.id(), 0);
        run("office", "arrive", purchase.id(), 0);
        var barrier = new CyclicBarrier(2);
        Callable<Boolean> pay = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            try {
                command("office", "pay", purchase.id(), "", "付款", 0, "6.00");
                return true;
            } catch (BusinessException e) {
                return false;
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(pay, pay));
            assertThat(List.of(results.getFirst().get(), results.getLast().get())).containsExactlyInAnyOrder(
                true,
                false
            );
        }
        assertThat(query.read("viewer").metrics().get("payments")).isZero();
    }

    @Test
    void versionAndCapacityAreBoundToTheWorkOrder() {
        Row order = run("sales", "win", run("sales", "lead", null, 80).id(), 0);
        assertThatThrownBy(() -> run("factory", "schedule", order.id(), 0)).isInstanceOf(BusinessException.class);
        Row v1 = command("factory", "product", null, "传动轴", "钢材", 0, "0");
        run("factory", "publish", v1.id(), 0);
        command("factory", "line", null, "慢线", "一车间", 20, "0");
        command("factory", "line", null, "快线", "二车间", 40, "0");
        Row work = run("factory", "schedule", order.id(), 0);
        assertThat(work.detail()).contains("快线", "V1");
        assertThatThrownBy(() -> run("factory", "plan", order.id(), 0)).isInstanceOf(BusinessException.class);
        Row v2 = command("factory", "product", null, "传动轴", "改良", 0, "0");
        run("factory", "publish", v2.id(), 0);
        Row next = run("sales", "win", run("sales", "lead", null, 20).id(), 0);
        assertThat(run("factory", "schedule", next.id(), 0).detail()).contains("慢线", "V2");
        assertThat(db.queryForObject(sql("test/reservation-version"), Long.class, work.id())).isEqualTo(v1.id());
        assertThat(query.read("admin").metrics().get("products")).isEqualTo(1L);
    }

    @Test
    void competingOrdersReserveDisjointDaysOnOneLine() throws Exception {
        Row draft = command("factory", "product", null, "传动轴", "工艺文件", 0, "0");
        run("factory", "publish", draft.id(), 0);
        command("factory", "line", null, "一线", "机加", 40, "0");
        Row a = run("sales", "win", run("sales", "lead", null, 41).id(), 0);
        Row b = run("sales", "win", run("sales", "lead", null, 41).id(), 0);
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(
                List.<Callable<Row>>of(
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return run("factory", "schedule", a.id(), 0);
                    },
                    () -> {
                        barrier.await(5, TimeUnit.SECONDS);
                        return run("factory", "schedule", b.id(), 0);
                    }
                )
            );
            for (var result : results) assertThat(result.get().kind()).isEqualTo("work");
        }
        var dates = db.query(sql("test/schedule-dates"), (rs, i) ->
            List.of(rs.getDate(1).toLocalDate(), rs.getDate(2).toLocalDate())
        );
        assertThat(dates).hasSize(2);
        assertThat(dates.getFirst().getLast()).isEqualTo(dates.getFirst().getFirst().plusDays(1));
        assertThat(dates.getLast().getFirst()).isEqualTo(dates.getFirst().getLast().plusDays(1));
    }

    @Test
    void officeSeesPaymentsOnlyForOwnPurchases() {
        Row purchase = run("admin", "purchase", null, 1);
        run("manager", "approve", purchase.id(), 0);
        run("admin", "arrive", purchase.id(), 0);
        assertThatThrownBy(() -> run("office", "pay", purchase.id(), 0)).isInstanceOf(BusinessException.class);
        run("admin", "pay", purchase.id(), 0);
        assertThat(query.read("office").records()).isEmpty();
        Row employee = run("admin", "hire", null, 0);
        assertThatThrownBy(() -> run("office", "transfer", employee.id(), 0)).isInstanceOf(BusinessException.class);
        Row lead = run("admin", "lead", null, 10);
        assertThatThrownBy(() -> run("sales", "follow", lead.id(), 0)).isInstanceOf(BusinessException.class);
    }

    @Test
    void rulesAreFrozenAtSubmissionAndEnforceSeparation() {
        Row rule = run("admin", "policy", null, 0);
        Row low = command("sales", "apply", null, "费用", "小额", 0, "9.99");
        assertThat(low.status()).isEqualTo("待审批");
        Row high = run("office", "purchase", null, 2);
        assertThat(high.status()).isEqualTo("待初审");
        run("admin", "disable", rule.id(), 0);
        assertThatThrownBy(() -> run("admin", "firstPass", high.id(), 0)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> run("manager", "approve", high.id(), 0)).isInstanceOf(BusinessException.class);
        run("manager", "firstPass", high.id(), 0);
        assertThatThrownBy(() -> run("manager", "finalPass", high.id(), 0)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> run("office", "arrive", high.id(), 0)).isInstanceOf(BusinessException.class);
        run("admin", "finalPass", high.id(), 0);
        run("office", "arrive", high.id(), 0);
        assertThat(run("sales", "apply", null, 0).status()).isEqualTo("待审批");
    }

    @Test
    void onlyAboveLimitSamplesTriggerMaintenance() {
        Row device = run("factory", "device", null, 75);
        run("factory", "sample", device.id(), 75);
        assertThat(query.read("factory").metrics().get("openRepairs")).isZero();
        Row reading = run("factory", "sample", device.id(), 76);
        assertThat(first("repair").parentId()).isEqualTo(reading.id());
        run("factory", "fix", first("repair").id(), 0);
        assertThat(query.read("factory").metrics()).containsEntry("openRepairs", 0L).containsEntry("alarms", 1L);
    }

    @Autowired
    AssistantController api;

    @Test
    void supportOnlyUsesPublishedAnswersAndSeparatesTickets() {
        Row draft = run("manager", "article", null, 0);
        AssistantController.Question question = new AssistantController.Question("传动轴");
        assertThat(api.support(() -> "viewer", question).answer()).contains("未找到");
        run("manager", "release", draft.id(), 0);
        assertThat(api.support(() -> "viewer", question).answer()).contains("来源 #" + draft.id());
        run("manager", "archive", draft.id(), 0);
        assertThat(api.support(() -> "manager", question).answer()).contains("未找到");
        Row ticket = run("office", "ticket", null, 0);
        assertThat(query.read("quality").records()).isEmpty();
        assertThatThrownBy(() -> run("factory", "reply", ticket.id(), 0)).isInstanceOf(BusinessException.class);
        run("sales", "reply", ticket.id(), 0);
        assertThat(query.read("office").records()).extracting(Row::status).containsExactly("已答复");
    }

    Row recipe(String code, int usage) {
        Row product = command("factory", "product", null, "传动轴", "工艺", 0, "0");
        Row part = command("factory", "component", product.id(), code, "轴承", usage, "0");
        run("factory", "publish", product.id(), 0);
        return part;
    }

    Row deliver(Row part, int qty) {
        Row buy = run("office", "buyMaterial", part.id(), qty);
        run("manager", "approve", buy.id(), 0);
        run("office", "arrive", buy.id(), 0);
        return first("raw");
    }

    MaterialBalance stock(String code) {
        return query
            .read("factory")
            .materials()
            .stream()
            .filter(b -> code.equals(b.code()))
            .findFirst()
            .orElseThrow();
    }

    @Test
    void kitMustBeReceivedReservedAndIssuedBeforeStarting() {
        Row part = recipe("br-02", 2);
        Row order = run("sales", "win", run("sales", "lead", null, 10).id(), 0);
        assertThat(stock("BR-02").shortage()).isEqualTo(20);
        assertThat(api.ask(() -> "office", new AssistantController.Question("缺料吗")).answer()).contains(
            "BR-02 缺 20 件"
        );
        assertThatThrownBy(() -> run("factory", "component", part.parentId(), 1)).isInstanceOf(BusinessException.class);
        Row raw = deliver(part, 20);
        assertThat(stock("BR-02").available()).isZero();
        assertThatThrownBy(() -> run("factory", "plan", order.id(), 0)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> run("office", "receiveRaw", raw.id(), 0)).isInstanceOf(BusinessException.class);
        run("warehouse", "receiveRaw", raw.id(), 0);
        assertThatThrownBy(() -> run("warehouse", "receiveRaw", raw.id(), 0)).isInstanceOf(BusinessException.class);
        Row work = run("factory", "plan", order.id(), 0);
        assertThat(work.status()).isEqualTo("待领料");
        assertThat(stock("BR-02")).isEqualTo(new MaterialBalance("BR-02", 0, 20, 20, 0, 0));
        assertThatThrownBy(() -> run("factory", "start", work.id(), 0)).isInstanceOf(BusinessException.class);
        run("warehouse", "issue", work.id(), 0);
        assertThatThrownBy(() -> run("warehouse", "issue", work.id(), 0)).isInstanceOf(BusinessException.class);
        assertThat(stock("BR-02").onHand()).isZero();
        assertThat(query.read("warehouse").metrics().get("stock")).isZero();
        run("factory", "start", work.id(), 0);
    }

    @Test
    void incompleteKitsRollBackAllComponentsAndCalendar() {
        Row draft = command("factory", "product", null, "传动轴", "工艺", 0, "0");
        Row a = command("factory", "component", draft.id(), "A", "钢材", 2, "0");
        assertThatThrownBy(() -> command("factory", "component", draft.id(), "a", "重复", 1, "0")).isInstanceOf(
            BusinessException.class
        );
        Row b = command("factory", "component", draft.id(), "B", "紧固件", 3, "0");
        run("factory", "publish", draft.id(), 0);
        run("factory", "line", null, 10);
        Row order = run("sales", "win", run("sales", "lead", null, 10).id(), 0);
        run("warehouse", "receiveRaw", deliver(a, 20).id(), 0);
        assertThatThrownBy(() -> run("factory", "schedule", order.id(), 0)).hasMessageContaining("缺 30");
        assertThat(db.queryForObject(sql("test/reservation-count"), Integer.class)).isZero();
        assertThat(query.read("admin").records()).noneMatch(
            r -> r.kind().equals("work") || r.kind().equals("allocation")
        );
        assertThat(stock("A").available()).isEqualTo(20);
        run("warehouse", "receiveRaw", deliver(b, 30).id(), 0);
        Row work = run("factory", "schedule", order.id(), 0);
        run("warehouse", "issue", work.id(), 0);
        assertThat(stock("A").onHand()).isZero();
        assertThat(stock("B").onHand()).isZero();
    }

    @Test
    void concurrentPlansCannotReserveTheSameRawUnits() throws Exception {
        Row part = recipe("A", 2);
        run("warehouse", "receiveRaw", deliver(part, 20).id(), 0);
        Row a = run("sales", "win", run("sales", "lead", null, 10).id(), 0);
        Row b = run("sales", "win", run("sales", "lead", null, 10).id(), 0);
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.of(a, b)
                .stream()
                .<Callable<Boolean>>map(order -> () -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        run("factory", "plan", order.id(), 0);
                        return true;
                    } catch (BusinessException e) {
                        assertThat(e.getMessage()).contains("缺 20");
                        return false;
                    }
                })
                .toList();
            var results = pool.invokeAll(jobs);
            assertThat(List.of(results.getFirst().get(), results.getLast().get())).containsExactlyInAnyOrder(
                true,
                false
            );
        }
        assertThat(stock("A")).isEqualTo(new MaterialBalance("A", 20, 20, 20, 0, 20));
    }

    @Test
    void reworkReusesPiecesButScrappingRequiresTheOriginalRecipeAgain() {
        Row part = recipe("OLD", 2);
        run("warehouse", "receiveRaw", deliver(part, 20).id(), 0);
        Row order = run("sales", "win", run("sales", "lead", null, 10).id(), 0);
        Row work = run("factory", "plan", order.id(), 0);
        run("warehouse", "issue", work.id(), 0);
        fulfill(run("factory", "start", work.id(), 0), 10, 9);
        Row reject = first("reject");
        Row repair = run("quality", "rework", reject.id(), 0);
        assertThatThrownBy(() -> run("quality", "scrap", reject.id(), 0)).isInstanceOf(BusinessException.class);
        run("factory", "start", repair.id(), 0);
        Row batch = run("factory", "report", repair.id(), 1);
        run("quality", "inspect", batch.id(), 0);
        Row scrap = run("quality", "scrap", first("reject").id(), 0);
        recipe("NEW", 3);
        assertThatThrownBy(() -> run("factory", "replace", scrap.id(), 0)).hasMessageContaining("OLD 需 2");
        assertThat(first("reject").status()).isEqualTo("已报废");
        run("warehouse", "receiveRaw", deliver(part, 2).id(), 0);
        Row replacement = run("factory", "replace", scrap.id(), 0);
        assertThat(stock("OLD").reserved()).isEqualTo(2);
        run("warehouse", "issue", replacement.id(), 0);
        fulfill(run("factory", "start", replacement.id(), 0), 1, 1);
        run("sales", "closeOrder", order.id(), 0);
        assertThat(query.read("admin").metrics())
            .containsEntry("produced", 12L)
            .containsEntry("signed", 10L)
            .containsEntry("rework", 1L);
        assertThat(query.read("admin").finance().orders().getFirst().material()).isEqualByComparingTo("20");
    }

    Row attach(Row draft, Row child, int units) {
        return command("factory", "assembly", draft.id(), Long.toString(child.id()), "", units, "0");
    }

    @Test
    void nestedRecipesMergeSharedLeavesAndPinArchivedVersions() {
        Row sub = command("factory", "product", null, "轴套", "装配", 0, "0");
        Row part = command("factory", "component", sub.id(), "R1", "密封圈", 2, "0");
        run("factory", "publish", sub.id(), 0);
        Row kit = command("factory", "product", null, "组件", "组装", 0, "0");
        attach(kit, sub, 3);
        assertThatThrownBy(() -> attach(kit, sub, 1)).hasMessageContaining("重复");
        run("factory", "publish", kit.id(), 0);
        Row top = command("factory", "product", null, "传动轴", "组装", 0, "0");
        attach(top, kit, 2);
        command("factory", "component", top.id(), "R1", "密封圈", 1, "0");
        run("factory", "publish", top.id(), 0);
        Row next = command("factory", "product", null, "轴套", "改版", 0, "0");
        assertThatThrownBy(() -> attach(next, top, 1)).hasMessageContaining("同名");
        assertThatThrownBy(() -> attach(next, kit, 1000000)).hasMessageContaining("超过");
        assertThat(db.queryForObject(sql("test/bom-link-count"), Integer.class)).isEqualTo(2);
        run("factory", "publish", next.id(), 0);
        Row order = run("sales", "win", run("sales", "lead", null, 2).id(), 0);
        assertThat(stock("R1").shortage()).isEqualTo(26);
        run("warehouse", "receiveRaw", deliver(part, 26).id(), 0);
        run("factory", "plan", order.id(), 0);
        assertThat(stock("R1").reserved()).isEqualTo(26);
        assertThat(first("allocation").qty()).isEqualTo(26);
    }

    @Test
    void materialCostsFollowIssueTimeAndLastIssueAbsorbsRounding() {
        Row part = recipe("A", 1);
        run("warehouse", "receiveRaw", deliver(part, 3).id(), 0);
        for (int i = 0; i < 3; i++) {
            Row order = run("sales", "win", run("sales", "lead", null, 1).id(), 0);
            Row work = run("factory", "plan", order.id(), 0);
            if (i == 1) run("warehouse", "receiveRaw", deliver(part, 1).id(), 0);
            run("warehouse", "issue", work.id(), 0);
            assertThat(query.read("manager").finance().orders().getFirst().material()).isEqualByComparingTo(
                List.of("3.33", "5.56", "5.56").get(i)
            );
        }
        assertThat(query.read("manager").finance().rawValue()).isEqualByComparingTo("5.55");
        Row order = run("sales", "win", run("sales", "lead", null, 1).id(), 0);
        run("warehouse", "issue", run("factory", "plan", order.id(), 0).id(), 0);
        Finance f = query.read("manager").finance();
        assertThat(f.orders().getFirst().material()).isEqualByComparingTo("5.55");
        assertThat(f.rawValue()).isZero();
        assertThat(f.orders().getLast().material()).isEqualByComparingTo("3.33");
    }

    @Test
    void financeSeparatesAccrualsFromCashAndRestrictsVisibility() {
        Row part = recipe("SL", 1);
        Row raw = deliver(part, 10);
        command("office", "pay", raw.parentId(), "", "付款", 0, "6");
        run("warehouse", "receiveRaw", raw.id(), 0);
        Row order = run("sales", "win", run("sales", "lead", null, 4).id(), 0);
        Row work = run("factory", "plan", order.id(), 0);
        assertThatThrownBy(() -> run("manager", "processing", work.id(), 0)).isInstanceOf(BusinessException.class);
        run("warehouse", "issue", work.id(), 0);
        fulfill(run("factory", "start", work.id(), 0), 4, 4);
        assertThatThrownBy(() -> run("factory", "processing", work.id(), 0)).isInstanceOf(BusinessException.class);
        command("manager", "processing", work.id(), "", "装配", 0, "2.25");
        assertThatThrownBy(() -> run("manager", "processing", work.id(), 0)).hasMessageContaining("已登记");
        assertThat(query.read("admin").finance().orders().getFirst().gross()).isNull();
        run("sales", "closeOrder", order.id(), 0);
        assertThatThrownBy(() -> run("admin", "processing", work.id(), 0)).isInstanceOf(BusinessException.class);
        command("manager", "collect", order.id(), "", "回款", 0, "7");
        Finance f = query.read("manager").finance();
        assertThat(f.payable()).isEqualByComparingTo("4");
        assertThat(f.receivable()).isEqualByComparingTo("3");
        assertThat(f.cashChange()).isEqualByComparingTo("1");
        assertThat(f.orders().getFirst().gross()).isEqualByComparingTo("3.75");
        assertThat(f.entries()).hasSize(8);
        assertThat(f.accounts().stream().map(Finance.Account::net).reduce(BigDecimal.ZERO, BigDecimal::add)).isZero();
        assertThat(api.ask(() -> "manager", new AssistantController.Question("毛利情况")).answer()).contains("3.75");
        for (String actor : List.of("sales", "warehouse", "viewer", "factory", "office", "quality")) {
            Dashboard info = query.read(actor);
            assertThat(info.finance()).isNull();
            assertThat(info.records()).noneMatch(r -> r.kind().equals("processing"));
            assertThat(api.ask(() -> actor, new AssistantController.Question("毛利情况")).answer()).contains("仅经理");
        }
    }

    @Test
    void sessionAndAuthorization() throws Exception {
        mvc.perform(get("/api/state")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/login")).andExpect(status().isForbidden());
        var session = (MockHttpSession) mvc
            .perform(
                post("/api/login")
                    .header("X-Leen", "1")
                    .contentType("application/json")
                    .content("{\"username\":\"viewer\",\"password\":\"isolated-test-only\"}")
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("viewer"))
            .andReturn()
            .getRequest()
            .getSession(false);
        mvc.perform(
            post("/api/actions")
                .session(session)
                .header("X-Leen", "1")
                .contentType("application/json")
                .content("{\"action\":\"lead\"}")
        ).andExpect(status().isForbidden());
        mvc.perform(
            post("/api/ask")
                .session(session)
                .header("X-Leen", "1")
                .contentType("application/json")
                .content("{\"question\":\"当前库存？\"}")
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mode").value("local"));
        mvc.perform(post("/api/logout").session(session).header("X-Leen", "1")).andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
    }
}
