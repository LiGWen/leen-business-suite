package com.leen.suite.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 两次 CI 分别使用 H2 和 PostgreSQL；账号、部门与角色使用唯一测试前缀，不依赖执行顺序。 */
@SpringBootTest(
    properties = {
        "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:access;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${TEST_DB_USER:sa}",
        "spring.datasource.password=${TEST_DB_PASSWORD:}",
        "LEEN_DEMO_PASSWORD=isolated-test-only",
        "spring.ai.model.chat=none",
    }
)
@AutoConfigureMockMvc
class AccessTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private MockHttpSession admin;
    private final String prefix = "r" + UUID.randomUUID().toString().substring(0, 8);
    private final String secret = UUID.randomUUID().toString();
    private final String account = prefix + "user";
    private long unit;

    private MockHttpSession login(String name, String password) throws Exception {
        var result = mvc
            .perform(
                post("/api/login")
                    .header("X-Leen", "1")
                    .contentType("application/json")
                    .content(json.writeValueAsBytes(Map.of("username", name, "password", password)))
            )
            .andExpect(status().isOk())
            .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private JsonNode request(
        MockHttpSession session,
        MockHttpServletRequestBuilder req,
        Object body,
        int expected
    ) throws Exception {
        if (body != null) req.contentType("application/json").content(json.writeValueAsBytes(body));
        var result = mvc
            .perform(req.session(session).header("X-Leen", "1").header("X-Leen-Api", "2"))
            .andReturn()
            .getResponse();
        var payload = json.readTree(result.getContentAsByteArray());
        assertThat(result.getStatus()).as("%s", payload.path("code")).isEqualTo(expected);
        return payload.path("data");
    }

    private JsonNode save(String suffix, Object body, int expected) throws Exception {
        return request(admin, put("/api/admin/" + suffix), body, expected);
    }

    private long department(String name) throws Exception {
        request(admin, post("/api/admin/departments"), Map.of("name", name), 200);
        for (var row : request(admin, get("/api/admin/directory"), null, 200).get("departments"))
            if (row.path("name").asText().equals(name)) return row.get("id").asLong();
        throw new AssertionError();
    }

    private void create(String name, long department) throws Exception {
        request(
            admin,
            post("/api/admin/users"),
            Map.of("username", name, "password", secret, "role", "sales", "departmentId", department),
            200
        );
    }

    @BeforeEach
    void prepare(@Autowired javax.sql.DataSource source) throws Exception {
        String url = source instanceof com.zaxxer.hikari.HikariDataSource pool ? pool.getJdbcUrl() : "";
        if (!url.startsWith("jdbc:h2:mem:") && !url.endsWith("/leen_ci_test")) throw new IllegalStateException(
            "Use isolated test database"
        );
        admin = login("admin", "isolated-test-only");
        unit = department(prefix);
        create(account, unit);
    }

    private void role(String code, String scope, int version, boolean enabled, String... keys) throws Exception {
        save(
            "access/roles",
            Map.of(
                "code",
                code,
                "label",
                code,
                "enabled",
                enabled,
                "scopeKey",
                scope,
                "permissions",
                keys,
                "version",
                version
            ),
            200
        );
    }

    private void assign(int version, String... roles) throws Exception {
        save("access/users/" + account, Map.of("roles", roles, "customAccess", true, "version", version), 200);
    }

    private long lead(String name) throws Exception {
        return request(
            login(name, secret),
            post("/api/actions"),
            Map.of("action", "lead", "title", name, "qty", 1, "amount", 20, "detail", "传动轴"),
            200
        )
            .get("id")
            .asLong();
    }

    @Test
    void independentScopesAndRevocation() throws Exception {
        long child = department(prefix + "child");
        long other = department(prefix + "other");
        save("departments/" + child + "/parent", Map.of("parentId", unit, "version", 1), 200);
        save("departments/" + unit + "/parent", Map.of("parentId", child, "version", 1), 400);
        request(admin, post("/api/admin/departments/" + unit + "/archive"), Map.of("version", 1), 400);
        create(prefix + "child", child);
        create(prefix + "other", other);
        create(prefix + "peer", unit);
        lead(account);
        lead(prefix + "child");
        lead(prefix + "peer");
        long hidden = lead(prefix + "other");
        var previous = login(account, secret);
        role(prefix, "TREE", 0, true, "menu:crm", "ledger:customers", "action:follow", "action:lead");
        role(prefix + "b", "ALL", 0, true, "menu:oa", "action:apply");
        assign(1, prefix, prefix + "b");
        request(previous, get("/api/me"), null, 401);
        var user = login(account, secret);
        assertThat(request(user, get("/api/me"), null, 200).get("modules").size()).isEqualTo(2);
        assertThat(request(user, get("/api/state"), null, 200).toString())
            .contains(prefix + "child", prefix + "peer")
            .doesNotContain(prefix + "other");
        assertThat(request(user, get("/api/crm/customers"), null, 200).get("records").size()).isEqualTo(3);
        request(user, post("/api/actions"), Map.of("action", "follow", "id", hidden, "detail", "回访"), 403);
        request(user, post("/api/actions"), Map.of("action", "win", "id", hidden), 403);
        request(user, post("/api/ask"), Map.of("question", "本月销售"), 403);
        request(user, get("/api/admin/access"), null, 403);
        role(prefix, "DEPARTMENT", 1, true, "menu:crm", "ledger:customers");
        request(user, get("/api/state"), null, 401);
        user = login(account, secret);
        assertThat(request(user, get("/api/crm/customers"), null, 200).get("records").size()).isEqualTo(2);
        role(prefix, "SELF", 2, true, "menu:crm", "ledger:customers");
        user = login(account, secret);
        assertThat(request(user, get("/api/crm/customers"), null, 200).get("records").size()).isOne();
        role(prefix, "SELF", 3, false, "menu:crm");
        request(login(account, secret), get("/api/crm/customers"), null, 403);
        assign(5);
        var revoked = login(account, secret);
        assertThat(request(revoked, get("/api/me"), null, 200).get("modules").size()).isZero();
        assertThat(request(revoked, get("/api/state"), null, 200).get("records").size()).isZero();
        assertThat(request(admin, get("/api/admin/access"), null, 200).get("history").toString())
            .contains(account, "TREE", "SELF")
            .doesNotContain(secret);
    }

    @Test
    void customerButtonsUseTheirOwnScopeAndVersion() throws Exception {
        create(prefix + "peer", unit);
        lead(account);
        lead(prefix + "peer");
        role(prefix, "DEPARTMENT", 0, true, "menu:crm", "ledger:customers");
        role(prefix + "b", "SELF", 0, true, "menu:crm", "ledger:customers", "button:memoAdd", "button:exportCustomers");
        assign(1, prefix, prefix + "b");
        var user = login(account, secret);
        var rows = request(user, post("/api/crm/customers/search"), Map.of(), 200).get("records");
        assertThat(rows.size()).isEqualTo(2);
        assertThat(rows.get(0).get("buttons").size()).isZero();
        assertThat(rows.get(1).get("buttons").toString()).contains("memoAdd", "exportCustomers");
        var endpoint = "/api/crm/customers/" + rows.get(1).path("id").asLong() + "/memo";
        var add = Map.of("text", "先寄样品", "operation", "memoAdd", "version", 1);
        request(user, put("/api/crm/customers/" + rows.get(0).path("id").asLong() + "/memo"), add, 409);
        request(user, put(endpoint), add, 200);
        request(user, put(endpoint), add, 409);
        request(user, put(endpoint), Map.of("text", "修改", "operation", "memoAdd", "version", 2), 409);
        request(user, put(endpoint), Map.of("text", "修改", "operation", "memoEdit", "version", 2), 403);
        request(user, put(endpoint), Map.of("text", "", "operation", "memoDelete", "version", 2), 403);
        var result = request(user, post("/api/crm/customers/export"), Map.of(), 200);
        assertThat(result.size()).isOne();
        assertThat(result.path(0).path("memo").asText()).isEqualTo("先寄样品");
        request(admin, put(endpoint), Map.of("text", "修改", "operation", "memoEdit", "version", 2), 200);
        request(admin, put(endpoint), Map.of("text", "", "operation", "memoDelete", "version", 3), 200);
        assign(2, prefix);
        request(login(account, secret), post("/api/crm/customers/export"), Map.of(), 403);
        assertThat(request(admin, get("/api/admin/access"), null, 200).toString()).doesNotContain(
            "revision",
            "passwordHash"
        );
    }

    @Test
    void profilePasswordAndPost() throws Exception {
        var old = login(account, secret);
        save("positions", Map.of("code", prefix, "label", prefix, "enabled", true), 200);
        save(
            "users/" + account + "/profile",
            Map.of("displayName", "示例", "contact", "分机 20", "positionCode", prefix, "version", 1),
            200
        );
        request(old, get("/api/me"), null, 401);
        save("positions", Map.of("code", prefix, "label", prefix, "enabled", false), 400);
        var beforeReset = login(account, secret);
        String changed = UUID.randomUUID().toString();
        save("users/" + account + "/password", Map.of("password", changed, "version", 2), 200);
        request(beforeReset, get("/api/me"), null, 401);
        request(admin, post("/api/login"), Map.of("username", account, "password", secret), 401);
        login(account, changed);
        assertThat(request(admin, get("/api/admin/profiles"), null, 200).toString())
            .contains("分机 20")
            .doesNotContain("assword", secret, changed);
    }

    @Test
    void switchingTabsAndMovingAColleague() throws Exception {
        var other = department(prefix + "outside");
        create(prefix + "peer", unit);
        lead(prefix + "peer");
        role(prefix, "DEPARTMENT", 0, true, "menu:crm", "ledger:customers");
        assign(1, prefix);
        var user = login(account, secret);
        request(user, get("/api/state").header("X-Leen-Actor", "admin"), null, 401);
        assertThat(request(user, get("/api/state"), null, 200).toString()).contains(prefix + "peer");
        save("users/" + prefix + "peer", Map.of("role", "sales", "departmentId", other, "enabled", true), 200);
        assertThat(request(user, get("/api/state"), null, 200).toString()).doesNotContain(prefix + "peer");
        assertThat(request(user, get("/api/crm/customers"), null, 200).get("records").size()).isZero();
        save("access/users/" + account, Map.of("roles", List.of(), "customAccess", false, "version", 1), 409);
        save("access/users/" + account, Map.of("roles", List.of(), "customAccess", false, "version", 2), 200);
        request(user, get("/api/state"), null, 401);
        assertThat(
            request(login(account, secret), get("/api/me"), null, 200).get("customAccess").asBoolean()
        ).isFalse();
    }

    @Test
    void concurrentRoleEditsHaveOneWinner() throws Exception {
        role(prefix, "SELF", 0, true, "menu:crm");
        assign(1, prefix);
        var previous = login(account, secret);
        var gate = new java.util.concurrent.CyclicBarrier(2);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var results = new ArrayList<java.util.concurrent.Future<Integer>>();
            for (String scope : List.of("TREE", "DEPARTMENT")) {
                var session = login("admin", "isolated-test-only");
                results.add(
                    pool.submit(() -> {
                        var body = Map.of(
                            "code",
                            prefix,
                            "label",
                            prefix,
                            "scopeKey",
                            scope,
                            "permissions",
                            List.of("menu:crm"),
                            "enabled",
                            true,
                            "version",
                            1
                        );
                        gate.await(10, java.util.concurrent.TimeUnit.SECONDS);
                        return mvc
                            .perform(
                                put("/api/admin/access/roles")
                                    .session(session)
                                    .header("X-Leen", "1")
                                    .contentType("application/json")
                                    .content(json.writeValueAsBytes(body))
                            )
                            .andReturn()
                            .getResponse()
                            .getStatus();
                    })
                );
            }
            assertThat(List.of(results.getFirst().get(), results.getLast().get())).containsExactlyInAnyOrder(200, 409);
        }
        request(previous, get("/api/me"), null, 401);
        var history = request(admin, get("/api/admin/access"), null, 200).get("history");
        int matches = 0;
        for (var row : history)
            if (
                row
                    .path("targetKey")
                    .asText()
                    .equals("角色:" + prefix)
            ) matches++;
        assertThat(matches).isEqualTo(2);
    }

    @Test
    void sharedOrdersKeepTheirCustomerMaskAndIndependentButtonScope() throws Exception {
        create(prefix + "peer", unit);
        var other = login(prefix + "peer", secret);
        var order = request(other, post("/api/actions"), Map.of("action", "win", "id", lead(prefix + "peer")), 200);
        role(prefix, "SELF", 0, true, "menu:crm", "menu:mes", "action:plan");
        role(prefix + "all", "ALL", 0, true, "menu:mes");
        assign(1, prefix, prefix + "all");
        var user = login(account, secret);
        var state = request(user, get("/api/state"), null, 200);
        var id = order.get("id").asLong();
        assertThat(state.get("rowActions").path(String.valueOf(id)).toString()).doesNotContain("plan");
        boolean found = false;
        for (var row : state.get("records"))
            if (row.path("id").asLong() == id) {
                found = true;
                assertThat(row.path("title").asText()).isEqualTo("客户 #" + id);
                assertThat(row.path("amount").decimalValue()).isZero();
            }
        assertThat(found).isTrue();
        request(user, post("/api/actions"), Map.of("action", "plan", "id", id), 403);
        assertThat(state.path("finance").isNull()).isTrue();
        assertThat(state.get("metrics").has("stock")).isFalse();
    }

    @Test
    void dictionaryTypeAndItsItemsCanBeDisabledWithoutDeletion() throws Exception {
        var user = login(account, secret);
        var type = Map.of("groupKey", "type", "code", prefix, "label", "渠道来源", "enabled", true, "version", 0);
        var value = Map.of("groupKey", prefix, "code", "web", "label", "网站", "enabled", true, "version", 0);
        save("settings", value, 400);
        save("settings", type, 200);
        save("settings", value, 200);
        save("settings", value, 409);
        assertThat(
            request(user, get("/api/preferences"), null, 200).path("dictionaries").path(prefix).path("web").asText()
        ).isEqualTo("网站");
        save(
            "settings",
            Map.of("groupKey", "type", "code", prefix, "label", "渠道来源", "enabled", false, "version", 1),
            200
        );
        assertThat(request(user, get("/api/preferences"), null, 200).path("dictionaries").has(prefix)).isFalse();
        request(user, put("/api/admin/settings"), type, 403);
        request(user, post("/api/admin/settings/refresh"), Map.of(), 403);
    }

    @Test
    void settingsAndNavigation() throws Exception {
        var menu = Map.of(
            "moduleKey",
            "crm",
            "category",
            "营销",
            "routePath",
            "/" + prefix,
            "positionNo",
            2,
            "label",
            "商机",
            "version",
            0
        );
        save("access/menus", menu, 200);
        save("access/menus", menu, 409);
        assertThat(request(admin, get("/api/me"), null, 200).get("navigation").toString()).contains(prefix);
        save(
            "access/roles",
            Map.of(
                "code",
                prefix,
                "label",
                prefix,
                "enabled",
                true,
                "scopeKey",
                "ALL",
                "permissions",
                List.of("menu:iam"),
                "version",
                0
            ),
            400
        );
        var user = login(account, secret);
        request(user, get("/api/preferences"), null, 200);
        save(
            "settings",
            Map.of(
                "groupKey",
                "expense",
                "code",
                prefix,
                "label",
                "耗材",
                "enabled",
                true,
                "positionNo",
                3,
                "version",
                0
            ),
            200
        );
        assertThat(request(user, get("/api/preferences"), null, 200).toString()).contains("耗材");
        save(
            "settings",
            Map.of("groupKey", "param", "code", "expenseLimit", "label", "10", "enabled", true, "version", 1),
            200
        );
        request(admin, post("/api/admin/settings/refresh"), Map.of(), 200);
        request(
            user,
            post("/api/actions"),
            Map.of("action", "apply", "amount", 20, "title", "耗材", "detail", "测试"),
            400
        );
        save(
            "settings",
            Map.of("groupKey", "param", "code", "expenseLimit", "label", "0", "enabled", true, "version", 2),
            200
        );
    }
}
