package com.ligwen.suite.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 通过真实会话验证管理员、个人账号和业务单据之间的边界。只连接隔离测试库。 */
@SpringBootTest(
    properties = {
        "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:directory;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${TEST_DB_USER:sa}",
        "spring.datasource.password=${TEST_DB_PASSWORD:}",
        "LEEN_DEMO_PASSWORD=isolated-test-only",
        "spring.ai.model.chat=none",
    }
)
@AutoConfigureMockMvc
class DirectoryTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate db;

    private MockHttpSession admin;
    private final String password = UUID.randomUUID().toString();
    private long departmentId;

    @BeforeEach
    void prepare() throws Exception {
        String url = db.getDataSource() instanceof com.zaxxer.hikari.HikariDataSource ds ? ds.getJdbcUrl() : "";
        if (!url.startsWith("jdbc:h2:mem:") && !url.endsWith("/leen_ci_test")) throw new IllegalStateException(
            "Use isolated test database"
        );
        db.update("delete from event_log");
        db.update("delete from document");
        db.update("delete from crm_customer");
        db.update("delete from identity_event");
        db.update("delete from staff_account");
        db.update("delete from department");
        admin = login("admin", "isolated-test-only");
        send(post("/api/admin/departments").session(admin), Map.of("name", "生产一部")).andExpect(status().isOk());
        departmentId = db.queryForObject("select id from department", Long.class);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(
            request.header("X-Leen", "1").contentType("application/json").content(json.writeValueAsBytes(body))
        );
    }

    private MockHttpSession login(String username, String secret) throws Exception {
        var result = send(post("/api/login"), Map.of("username", username, "password", secret))
            .andExpect(status().isOk())
            .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private ResultActions create(String username, String role) throws Exception {
        return send(
            post("/api/admin/users").session(admin),
            Map.of("username", username, "password", password, "role", role, "departmentId", departmentId)
        );
    }

    private void change(String name, String role, boolean enabled) throws Exception {
        send(
            put("/api/admin/users/" + name).session(admin),
            Map.of("role", role, "departmentId", departmentId, "enabled", enabled)
        ).andExpect(status().isOk());
    }

    private ResultActions act(MockHttpSession session, Object body) throws Exception {
        return send(post("/api/actions").session(session), body);
    }

    @Test
    void customerLedgerSeparatesAccountsAndCountsEachContractOnce() throws Exception {
        create("staff.one", "sales").andExpect(status().isOk());
        var staff = login("staff.one", password);
        var sales = login("sales", "isolated-test-only");
        var quote = Map.of("action", "lead", "title", "客户甲", "detail", "夹具", "qty", 4, "amount", 1200);
        act(staff, quote).andExpect(status().isOk());
        long id = db.queryForObject("select document_id from crm_opportunity", Long.class);
        for (String text : java.util.List.of("确认图纸", "小批试制")) {
            act(staff, Map.of("action", "follow", "id", id, "detail", text)).andExpect(status().isOk());
        }
        // 管理员代办不能改变客户归属，也不能用请求中的数量或价格覆盖报价。
        act(admin, Map.of("action", "win", "id", id, "qty", 1, "amount", 2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.qty").value(4))
            .andExpect(jsonPath("$.amount").value(1200));
        act(staff, quote).andExpect(status().isOk());
        act(sales, quote).andExpect(status().isOk());
        String path = "/api/crm/customers";
        mvc.perform(get(path).session(staff).param("keyword", "户甲"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.records.length()").value(1))
            .andExpect(jsonPath("$.records[0].owner").value("staff.one"))
            .andExpect(jsonPath("$.records[0].opportunities").value(2))
            .andExpect(jsonPath("$.records[0].active").value(1))
            .andExpect(jsonPath("$.records[0].followUps").value(2))
            .andExpect(jsonPath("$.records[0].orders").value(1))
            .andExpect(jsonPath("$.records[0].contractAmount").value(1200));
        mvc.perform(get(path).session(sales))
            .andExpect(jsonPath("$.records.length()").value(1))
            .andExpect(jsonPath("$.records[0].orders").value(0));
        mvc.perform(get("/api/state").session(sales)).andExpect(
            jsonPath("$.records[?(@.kind == 'order')].title", hasItem("客户甲"))
        );
        mvc.perform(get(path).session(admin)).andExpect(jsonPath("$.records.length()").value(2));
        mvc.perform(get(path).session(staff).param("keyword", "%")).andExpect(jsonPath("$.records").isEmpty());
        mvc.perform(get("/api/wms/movements").session(staff)).andExpect(status().isForbidden());
        change("staff.one", "warehouse", true);
        mvc.perform(get(path).session(staff)).andExpect(status().isUnauthorized());
        var warehouse = login("staff.one", password);
        mvc.perform(get(path).session(warehouse)).andExpect(status().isForbidden());
        mvc.perform(get("/api/wms/movements").session(warehouse)).andExpect(status().isOk());
    }

    @Test
    void ledgerPagesHaveStableOrderAndValidateBounds() throws Exception {
        for (int i = 0; i < 11; i++) act(
            admin,
            Map.of("action", "lead", "title", "客户" + i, "detail", "夹具", "qty", 1, "amount", 2)
        ).andExpect(status().isOk());
        var manager = login("manager", "isolated-test-only");
        String path = "/api/crm/customers";
        mvc.perform(get(path).session(manager))
            .andExpect(jsonPath("$.more").value(true))
            .andExpect(jsonPath("$.records.length()").value(10))
            .andExpect(jsonPath("$.records[0].customer").value("客户10"));
        mvc.perform(get(path).param("page", "2").session(manager))
            .andExpect(jsonPath("$.more").value(false))
            .andExpect(jsonPath("$.records.length()").value(1))
            .andExpect(jsonPath("$.records[0].customer").value("客户0"));
        for (String endpoint : java.util.List.of(path, "/api/wms/movements")) {
            mvc.perform(get(endpoint).session(manager).param("page", "0")).andExpect(status().isBadRequest());
            mvc.perform(get(endpoint).session(manager).param("keyword", "a".repeat(121))).andExpect(
                status().isBadRequest()
            );
        }
    }

    @Test
    void directoryRequiresAdminAndKeepsCredentialsPrivate() throws Exception {
        create("operator", "sales").andExpect(status().isOk());
        var staff = login("operator", password);
        mvc.perform(get("/api/me").session(staff))
            .andExpect(jsonPath("$.role").value("sales"))
            .andExpect(jsonPath("$.department").value("生产一部"))
            .andExpect(jsonPath("$.actions", hasItem("lead")))
            .andExpect(jsonPath("$.modules", not(hasItem("iam"))));
        mvc.perform(get("/api/admin/directory").session(staff)).andExpect(status().isForbidden());
        send(post("/api/admin/departments").session(staff), Map.of("name", "测试")).andExpect(status().isForbidden());
        send(post("/api/login"), Map.of("username", "operator", "password", "wrong")).andExpect(
            status().isUnauthorized()
        );
        String hash = db.queryForObject("select password_hash from staff_account", String.class);
        assertThat(hash).isNotEqualTo(password);
        String response = mvc
            .perform(get("/api/admin/directory").session(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.logins[0].event").value("登录失败"))
            .andReturn()
            .getResponse()
            .getContentAsString();
        assertThat(response).doesNotContain(hash, password, "password");
    }

    @Test
    void invalidAssignmentsCannotCreateOrReplaceBuiltIns() throws Exception {
        create("sales", "sales").andExpect(status().isBadRequest());
        create("operator", "admin").andExpect(status().isBadRequest());
        create("operator", "missing").andExpect(status().isBadRequest());
        create("operator", "office").andExpect(status().isOk());
        create("operator", "office").andExpect(status().isBadRequest());
        send(
            put("/api/admin/users/operator").session(admin),
            Map.of("role", "office", "departmentId", -1, "enabled", true)
        ).andExpect(status().isBadRequest());
        send(post("/api/admin/departments").session(admin), Map.of("name", " 生产一部 ")).andExpect(
            status().isBadRequest()
        );
        assertThat(db.queryForObject("select count(*) from staff_account", Integer.class)).isEqualTo(1);
    }

    @Test
    void personalSalesAccountsOwnDifferentLeadsAndAuditUsesRealName() throws Exception {
        create("staff.one", "sales").andExpect(status().isOk());
        create("staff.two", "sales").andExpect(status().isOk());
        var first = login("staff.one", password);
        var second = login("staff.two", password);
        act(first, Map.of("action", "lead", "title", "客户甲", "detail", "套件", "qty", 1, "amount", 25))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.owner").value("staff.one"));
        long id = db.queryForObject("select id from document where kind='lead'", Long.class);
        mvc.perform(get("/api/state").session(second)).andExpect(jsonPath("$.records").isEmpty());
        act(second, Map.of("action", "win", "id", id)).andExpect(status().isForbidden());
        act(first, Map.of("action", "win", "id", id)).andExpect(status().isOk());
        mvc.perform(get("/api/state").session(first)).andExpect(jsonPath("$.audit[0].actor").value("staff.one"));
        change("staff.one", "viewer", true);
        mvc.perform(get("/api/me").session(first)).andExpect(status().isUnauthorized());
        var readOnly = login("staff.one", password);
        act(readOnly, Map.of("action", "lead")).andExpect(status().isForbidden());
        mvc.perform(get("/api/state").session(readOnly))
            .andExpect(jsonPath("$.records.length()").value(1))
            .andExpect(jsonPath("$.records[0].amount").value(0))
            .andExpect(jsonPath("$.finance").doesNotExist());
    }

    @Test
    void departmentChangeRequiresFreshLoginEvenWithTheSameRole() throws Exception {
        create("line.one", "factory").andExpect(status().isOk());
        var original = login("line.one", password);
        send(post("/api/admin/departments").session(admin), Map.of("name", "生产二部")).andExpect(status().isOk());
        departmentId = db.queryForObject("select id from department where name=?", Long.class, "生产二部");
        change("line.one", "factory", true);
        mvc.perform(get("/api/state").session(original)).andExpect(status().isUnauthorized());
        var current = login("line.one", password);
        mvc.perform(get("/api/me").session(current)).andExpect(jsonPath("$.department").value("生产二部"));
    }

    @Test
    void personalPurchasesStayWithTheirBuyerAndRequireTheCurrentOfficeRole() throws Exception {
        create("buyer.one", "office").andExpect(status().isOk());
        create("buyer.two", "office").andExpect(status().isOk());
        var buyer = login("buyer.one", password);
        var peer = login("buyer.two", password);
        act(
            buyer,
            Map.of("action", "purchase", "title", "示例供应商", "detail", "轴承", "qty", 2, "amount", 40)
        ).andExpect(status().isOk());
        long id = db.queryForObject("select id from document where kind='purchase'", Long.class);
        act(admin, Map.of("action", "approve", "id", id, "detail", "同意")).andExpect(status().isOk());
        var arrival = Map.of("action", "arrive", "id", id);
        act(peer, arrival).andExpect(status().isForbidden());
        act(buyer, arrival).andExpect(status().isOk());
        var payment = Map.of("action", "pay", "id", id, "amount", 20, "detail", "支付凭据");
        act(peer, payment).andExpect(status().isForbidden());
        act(admin, payment).andExpect(status().isOk());
        // 管理员代付的记录仍须计入原采购经办人看到的未结余额。
        mvc.perform(get("/api/state").session(buyer)).andExpect(jsonPath("$.records.length()").value(2));
        mvc.perform(get("/api/state").session(peer)).andExpect(jsonPath("$.records").isEmpty());
        change("buyer.one", "viewer", true);
        var viewer = login("buyer.one", password);
        mvc.perform(get("/api/state").session(viewer)).andExpect(jsonPath("$.records").isEmpty());
    }

    @Test
    void disablingAndReenablingDoesNotRestoreOldSessions() throws Exception {
        create("supervisor", "manager").andExpect(status().isOk());
        var first = login("supervisor", password);
        var other = login("supervisor", password);
        mvc.perform(get("/api/state").session(first)).andExpect(jsonPath("$.finance").exists());
        act(first, Map.of("action", "apply", "title", "差旅", "detail", "申请", "amount", 10)).andExpect(
            status().isOk()
        );
        long id = db.queryForObject("select id from document where kind='expense'", Long.class);
        act(first, Map.of("action", "approve", "id", id, "detail", "通过")).andExpect(status().isForbidden());
        change("supervisor", "manager", false);
        act(first, Map.of("action", "apply")).andExpect(status().isUnauthorized());
        send(post("/api/login"), Map.of("username", "supervisor", "password", password)).andExpect(
            status().isUnauthorized()
        );
        change("supervisor", "manager", true);
        mvc.perform(get("/api/state").session(other)).andExpect(status().isUnauthorized());
        login("supervisor", password);
    }
}
