package com.leen.suite.app;

import static com.leen.suite.app.TestSql.sql;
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
        db.update(sql("test/clear-events"));
        db.update(sql("test/clear-documents"));
        db.update(sql("test/clear-customers"));
        db.update(sql("test/clear-identity-events"));
        db.update(sql("test/clear-staff"));
        db.update(sql("test/clear-departments"));
        admin = login("admin", "isolated-test-only");
        send(post("/api/admin/departments").session(admin), Map.of("name", "生产一部")).andExpect(status().isOk());
        departmentId = db.queryForObject(sql("test/department-id"), Long.class);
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

    @org.junit.jupiter.api.Nested
    class ApiContract {

        /** 核对 HTTP 状态及响应头和响应体共用的请求编号。 */
        private ResultActions contract(ResultActions result, int statusCode, String code) throws Exception {
            var response = result.andExpect(status().is(statusCode)).andReturn().getResponse();
            String id = response.getHeader("X-Request-Id");
            assertThat(id).isNotBlank();
            var body = json.readTree(response.getContentAsByteArray());
            assertThat(body.size()).isEqualTo(4);
            assertThat(body.path("code").asText()).isEqualTo(code);
            assertThat(body.path("requestId").asText()).isEqualTo(id);
            assertThat(body.path("message").asText()).isNotBlank();
            assertThat(body.has("data")).isTrue();
            assertThat(body.path("data").isNull()).isEqualTo(statusCode >= 400);
            return result;
        }

        @Test
        void negotiatedLoginAndFilterErrorsKeepHttpSemantics() throws Exception {
            contract(mvc.perform(get("/api/me").header("X-Leen-Api", 2)), 401, "UNAUTHENTICATED");
            mvc.perform(get("/api/me")).andExpect(status().isUnauthorized()).andExpect(content().string(""));
            contract(
                send(post("/api/login").header("X-Leen-Api", 2), Map.of("username", "sales", "password", password)),
                401,
                "IAM_LOGIN_FAILED"
            ).andExpect(content().string(not(containsString(password))));
            var login = contract(
                send(
                    post("/api/login").header("X-Leen-Api", 2),
                    Map.of("username", "sales", "password", "isolated-test-only")
                ),
                200,
                "OK"
            )
                .andExpect(jsonPath("$.data.username").value("sales"))
                .andReturn();
            var sales = (MockHttpSession) login.getRequest().getSession(false);
            contract(mvc.perform(get("/api/admin/directory").session(sales).header("X-Leen-Api", 2)), 403, "FORBIDDEN");
            contract(mvc.perform(post("/api/actions").session(sales).header("X-Leen-Api", 2)), 403, "FORBIDDEN");
            contract(
                send(post("/api/actions").session(sales).header("X-Leen-Api", 2), Map.of("action", "pay")),
                403,
                "FORBIDDEN"
            );
            contract(mvc.perform(get("/api/me").session(sales).header("X-Leen-Api", 2)), 200, "OK");
            mvc.perform(get("/actuator/health").header("X-Leen-Api", 2))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.data").doesNotExist());
        }

        @Test
        void newActionAndPageResponsesCoexistWithLegacyGetAndPost() throws Exception {
            var sales = login("sales", "isolated-test-only");
            var body = Map.of("action", "lead", "title", "  新客户  ", "detail", "传动轴", "qty", 2, "amount", 99);
            var response = contract(send(post("/api/actions").session(sales).header("X-Leen-Api", 2), body), 200, "OK")
                .andExpect(jsonPath("$.data.title").value("新客户"))
                .andExpect(jsonPath("$.data.owner").value("sales"))
                .andExpect(jsonPath("$.data.amount").value(99))
                .andReturn()
                .getResponse();
            String id = response.getHeader("X-Request-Id");
            contract(
                send(
                    post("/api/admin/operations/search").session(admin).header("X-Leen-Api", 2),
                    Map.of("keyword", id)
                ),
                200,
                "OK"
            )
                .andExpect(jsonPath("$.data.records[0].operation").value("business.lead"))
                .andExpect(jsonPath("$.data.records[0].requestId").value(id));
            String path = "/api/crm/customers";
            var legacy = mvc
                .perform(get(path).session(sales))
                .andExpect(jsonPath("$.records.length()").value(1))
                .andExpect(jsonPath("$.more").value(false))
                .andExpect(jsonPath("$.page").doesNotExist())
                .andReturn()
                .getResponse();
            send(post(path + "/search").session(sales), Map.of()).andExpect(
                content().bytes(legacy.getContentAsByteArray())
            );
            contract(
                send(
                    post(path + "/search")
                        .session(sales)
                        .header("X-Leen-Api", 2),
                    Map.of()
                ),
                200,
                "OK"
            )
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.more").value(false));
            contract(mvc.perform(get(path).param("page", "2").session(sales).header("X-Leen-Api", 2)), 200, "OK")
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.records").isEmpty());
        }

        @Test
        void businessAndMvcFailuresAreClassifiedWithoutLeakingInput() throws Exception {
            String path = "/api/admin/departments";
            var duplicate = Map.of("name", "生产一部");
            send(post(path).session(admin), duplicate)
                .andExpect(jsonPath("$.code").value("BUSINESS_400"))
                .andExpect(jsonPath("$.data").doesNotExist());
            contract(send(post(path).session(admin).header("X-Leen-Api", 2), duplicate), 400, "IAM_DEPARTMENT_EXISTS");
            contract(
                send(
                    put(path + "/" + departmentId)
                        .session(admin)
                        .header("X-Leen-Api", 2),
                    Map.of("version", 9, "name", "新名称")
                ),
                409,
                "IAM_DEPARTMENT_CONFLICT"
            );
            contract(send(post(path).session(admin).header("X-Leen-Api", 2), Map.of("name", "")), 400, "VALIDATION");
            contract(
                send(
                    put(path + "/wrong")
                        .session(admin)
                        .header("X-Leen-Api", 2),
                    duplicate
                ),
                400,
                "VALIDATION"
            );
            contract(
                send(
                    post("/api/actions").session(admin).header("X-Leen-Api", 2),
                    Map.of("action", "lead", "owner", password)
                ),
                400,
                "INVALID_JSON"
            ).andExpect(content().string(not(containsString(password))));
            contract(
                send(
                    post("/api/actions").session(admin).header("X-Leen-Api", 2),
                    Map.of("action", "lead", "title", "客户", "qty", 2)
                ),
                400,
                "CRM_INVALID_QUOTE"
            );
            contract(
                mvc.perform(get("/api/actions").session(admin).header("X-Leen-Api", 2)),
                405,
                "METHOD_NOT_ALLOWED"
            ).andExpect(header().string("Allow", containsString("POST")));
            contract(mvc.perform(get("/api/missing").session(admin).header("X-Leen-Api", 2)), 404, "NOT_FOUND");
            contract(
                mvc.perform(
                    post(path)
                        .session(admin)
                        .header("X-Leen-Api", 2)
                        .header("X-Leen", 1)
                        .contentType("text/plain")
                        .content("wrong")
                ),
                415,
                "UNSUPPORTED_MEDIA_TYPE"
            );
        }

        @Test
        void directoryViewExposesOnlyThePublicAssignmentFields() throws Exception {
            create("sample.user", "sales").andExpect(status().isOk());
            change("sample.user", "office", false);
            var response = contract(
                mvc.perform(get("/api/admin/directory").session(admin).header("X-Leen-Api", 2)),
                200,
                "OK"
            )
                .andReturn()
                .getResponse();
            var member = json.readTree(response.getContentAsByteArray()).at("/data/users/0");
            assertThat(member.size()).isEqualTo(4);
            assertThat(member.path("username").asText()).isEqualTo("sample.user");
            assertThat(member.path("role").asText()).isEqualTo("office");
            assertThat(member.path("departmentId").asLong()).isEqualTo(departmentId);
            assertThat(member.path("enabled").booleanValue()).isFalse();
            assertThat(member.path("enabled").isBoolean()).isTrue();
        }
    }

    @Test
    void departmentChangesKeepCreationAuditAndRejectStaleVersions() throws Exception {
        String path = "/api/admin/departments/" + departmentId;
        var initial = mvc
            .perform(get("/api/admin/directory").session(admin))
            .andExpect(jsonPath("$.departments[0].createdBy").value("admin"))
            .andExpect(jsonPath("$.departments[0].createdAt").isNotEmpty())
            .andExpect(jsonPath("$.departments[0].version").value(1))
            .andReturn()
            .getResponse();
        String createdAt = json.readTree(initial.getContentAsByteArray()).at("/departments/0/createdAt").asText();
        var rename = Map.of("name", "装配一部", "version", 1);
        send(put(path).session(login("sales", "isolated-test-only")), rename).andExpect(status().isForbidden());
        send(put(path).session(admin), Map.of("name", "装配一部", "version", 1, "updatedBy", "other")).andExpect(
            status().isBadRequest()
        );
        send(put(path).session(admin), rename).andExpect(status().isOk());
        send(put(path).session(admin), Map.of("name", "旧窗口", "version", 1)).andExpect(status().isConflict());
        send(post(path + "/archive").session(admin), Map.of("version", 1)).andExpect(status().isConflict());
        send(post(path + "/archive").session(admin), Map.of("version", 2)).andExpect(status().isOk());
        mvc.perform(get("/api/admin/directory").session(admin))
            .andExpect(jsonPath("$.departments").isEmpty())
            .andExpect(jsonPath("$.archivedDepartments[0].version").value(3))
            .andExpect(jsonPath("$.archivedDepartments[0].updatedBy").value("admin"))
            .andExpect(jsonPath("$.archivedDepartments[0].updatedAt").isNotEmpty());
        create("line.one", "factory").andExpect(status().isBadRequest());
        send(post("/api/admin/departments").session(admin), Map.of("name", "装配一部")).andExpect(
            status().isBadRequest()
        );
        send(put(path).session(admin), Map.of("name", "已归档", "version", 3)).andExpect(status().isConflict());
        send(post(path + "/restore").session(admin), Map.of("version", 2)).andExpect(status().isConflict());
        send(post(path + "/restore").session(admin), Map.of("version", 3)).andExpect(status().isOk());
        send(post(path + "/restore").session(admin), Map.of("version", 4)).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/directory").session(admin))
            .andExpect(jsonPath("$.archivedDepartments").isEmpty())
            .andExpect(jsonPath("$.departments[0].id").value((int) departmentId))
            .andExpect(jsonPath("$.departments[0].name").value("装配一部"))
            .andExpect(jsonPath("$.departments[0].version").value(4))
            .andExpect(jsonPath("$.departments[0].createdAt").value(createdAt))
            .andExpect(jsonPath("$.logins[0].event").value("恢复部门 #" + departmentId));
        create("line.one", "factory").andExpect(status().isOk());
    }

    @Test
    void renameRefreshesMemberSessionsAndEvenDisabledAccountsPreventArchive() throws Exception {
        create("line.one", "factory").andExpect(status().isOk());
        var original = login("line.one", password);
        String path = "/api/admin/departments/" + departmentId;
        send(post(path + "/archive").session(admin), Map.of("version", 1)).andExpect(status().isBadRequest());
        send(put(path).session(admin), Map.of("name", "装配一部", "version", 1)).andExpect(status().isOk());
        mvc.perform(get("/api/me").session(original)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").session(login("line.one", password))).andExpect(
            jsonPath("$.department").value("装配一部")
        );
        change("line.one", "factory", false);
        send(post(path + "/archive").session(admin), Map.of("version", 2)).andExpect(status().isBadRequest());
    }

    @Test
    void concurrentArchiveAndAssignmentCannotLeaveAnArchivedMembership() throws Exception {
        var other = login("admin", "isolated-test-only");
        var start = new java.util.concurrent.CyclicBarrier(2);
        try (var threads = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var assignment = threads.submit(() -> {
                start.await(5, java.util.concurrent.TimeUnit.SECONDS);
                return create("line.one", "factory").andReturn().getResponse().getStatus();
            });
            var archive = threads.submit(() -> {
                start.await(5, java.util.concurrent.TimeUnit.SECONDS);
                return send(
                    post("/api/admin/departments/" + departmentId + "/archive").session(other),
                    Map.of("version", 1)
                )
                    .andReturn()
                    .getResponse()
                    .getStatus();
            });
            assertThat(java.util.List.of(assignment.get(), archive.get())).containsExactlyInAnyOrder(200, 400);
            var result = mvc.perform(get("/api/admin/directory").session(admin)).andReturn().getResponse();
            var directory = json.readTree(result.getContentAsByteArray());
            assertThat(directory.path("departments").size()).isEqualTo(directory.path("users").size());
            assertThat(directory.path("archivedDepartments").size()).isEqualTo(archive.get() == 200 ? 1 : 0);
        }
    }

    @Test
    void auditLinksRejectedAndSuccessfulRequestsWithoutRecordingBodies() throws Exception {
        var failed = send(post("/api/admin/departments").session(admin), Map.of("name", "生产一部"))
            .andExpect(status().isBadRequest())
            .andReturn()
            .getResponse();
        String id = failed.getHeader("X-Request-Id");
        assertThat(id).isNotBlank();
        assertThat(json.readTree(failed.getContentAsByteArray()).path("requestId").asText()).isEqualTo(id);
        String path = "/api/admin/operations/search";
        send(post(path).session(admin), Map.of("keyword", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.records.length()").value(1))
            .andExpect(jsonPath("$.records[0].actor").value("admin"))
            .andExpect(jsonPath("$.records[0].operation").value("department.create"))
            .andExpect(jsonPath("$.records[0].status").value(400))
            .andExpect(jsonPath("$.records[0].durationMs").isNumber());
        var other = login("sales", "isolated-test-only");
        send(post(path).session(other), Map.of()).andExpect(status().isForbidden());
        send(post(path), Map.of()).andExpect(status().isUnauthorized());
        send(post("/api/admin/departments").session(admin), Map.of("name", "  "))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION"));
        act(other, Map.of("action", "lead", "title", "私有客户", "detail", "部件", "qty", 1, "amount", 10)).andExpect(
            status().isOk()
        );
        send(post("/api/login"), Map.of("username", password, "password", password)).andExpect(
            status().isUnauthorized()
        );
        var result = send(post(path).session(admin), Map.of())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.records[0].actor").value("anonymous"))
            .andExpect(jsonPath("$.records[1].operation").value("business.lead"))
            .andExpect(jsonPath("$.records[1].actor").value("sales"))
            .andExpect(jsonPath("$.records[2].operation").value("department.create"))
            .andExpect(jsonPath("$.records[2].status").value(400))
            .andReturn()
            .getResponse();
        assertThat(json.readTree(result.getContentAsByteArray()).toString()).doesNotContain(
            password,
            "私有客户",
            "生产一部"
        );
    }

    @Test
    void searchesUseValidatedBodiesAndRetainRoleChecks() throws Exception {
        for (String path : java.util.List.of(
            "/api/crm/customers/search",
            "/api/wms/movements/search",
            "/api/admin/operations/search"
        )) {
            send(post(path).session(admin), Map.of())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records").isArray());
            send(post(path).session(admin), Map.of("page", 0)).andExpect(status().isBadRequest());
            send(post(path).session(admin), Map.of("keyword", "长".repeat(121))).andExpect(status().isBadRequest());
            send(post(path).session(admin), Map.of("page", 1.5)).andExpect(status().isBadRequest());
            send(post(path).session(admin), Map.of("actor", "admin")).andExpect(status().isBadRequest());
        }
        send(post("/api/wms/movements/search").session(login("sales", "isolated-test-only")), Map.of()).andExpect(
            status().isForbidden()
        );
    }

    @Test
    void customerLedgerSeparatesAccountsAndCountsEachContractOnce() throws Exception {
        create("staff.one", "sales").andExpect(status().isOk());
        var staff = login("staff.one", password);
        var sales = login("sales", "isolated-test-only");
        var quote = Map.of("action", "lead", "title", "客户甲", "detail", "夹具", "qty", 4, "amount", 1200);
        act(staff, quote).andExpect(status().isOk());
        long id = db.queryForObject(sql("test/opportunity-id"), Long.class);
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
    void operationPageStartsWithThePreviousProbeRow() throws Exception {
        var ids = new java.util.ArrayList<String>();
        for (int i = 0; i < 11; i++) {
            var response = send(post("/api/admin/departments").session(admin), Map.of("name", "装配" + i))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
            ids.add(response.getHeader("X-Request-Id"));
        }
        String path = "/api/admin/operations/search";
        send(post(path).session(admin), Map.of("keyword", "department.create", "page", 1))
            .andExpect(jsonPath("$.more").value(true))
            .andExpect(jsonPath("$.records.length()").value(10))
            .andExpect(jsonPath("$.records[9].requestId").value(ids.get(1)));
        send(post(path).session(admin), Map.of("keyword", "department.create", "page", 2)).andExpect(
            jsonPath("$.records[0].requestId").value(ids.getFirst())
        );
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
        String hash = db.queryForObject(sql("test/account-hash"), String.class);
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
        assertThat(db.queryForObject(sql("test/account-count"), Integer.class)).isEqualTo(1);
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
        long id = db.queryForObject(sql("test/lead-id"), Long.class);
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
        departmentId = db.queryForObject(sql("test/find-department"), Long.class, "生产二部");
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
        long id = db.queryForObject(sql("test/purchase-id"), Long.class);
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
        long id = db.queryForObject(sql("test/expense-id"), Long.class);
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
