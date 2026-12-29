package com.ligwen.suite.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ligwen.suite.ai.AssistantController;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Row;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Exercise the real Spring AI HTTP client against a loopback fixture, never a paid model. */
@SpringBootTest(
    properties = {
        "spring.datasource.url=jdbc:h2:mem:chat;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "LEEN_DEMO_PASSWORD=isolated-test-only",
        "spring.ai.model.chat=openai",
        "LEEN_SUPPORT_AI=true",
        "spring.ai.openai.api-key=local-fixture",
    }
)
class ChatTest {

    static HttpServer fixture;
    static final AtomicReference<String> request = new AtomicReference<>();

    @Autowired
    AssistantController api;

    @Autowired
    Workflow workflow;

    @DynamicPropertySource
    static void endpoint(DynamicPropertyRegistry properties) throws Exception {
        fixture = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fixture.createContext("/v1/chat/completions", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] json = """
            {"id":"local","object":"chat.completion","created":1234567890,"model":"test",
             "choices":[{"index":0,"message":{"role":"assistant","content":"库存为零"},"finish_reason":"stop"}],
             "usage":{"prompt_tokens":5,"completion_tokens":3,"total_tokens":8}}
            """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, json.length);
            try (var out = exchange.getResponseBody()) {
                out.write(json);
            }
        });
        fixture.start();
        properties.add("spring.ai.openai.base-url", () -> "http://127.0.0.1:" + fixture.getAddress().getPort());
    }

    @AfterAll
    static void close() {
        fixture.stop(0);
    }

    @Test
    void supportSendsOnlyTheSelectedPublishedAnswer() throws Exception {
        Row article = workflow.execute("manager", new Command("article", null, "物流查询", "核对签收单", null, null));
        workflow.execute("manager", new Command("release", article.id(), null, null, null, null));
        workflow.execute("manager", new Command("article", null, "物流查询", "保密草稿", null, null));
        workflow.execute("office", new Command("ticket", null, "物流查询", "内部工单", null, null));
        var reply = api.support(() -> "manager", new AssistantController.Question("怎么查询物流？"));
        assertThat(reply.mode()).isEqualTo("spring-ai");
        assertThat(reply.answer()).contains("来源 #" + article.id());
        String messages = new ObjectMapper().readTree(request.get()).path("messages").toString();
        assertThat(messages).contains("核对签收单", "怎么查询物流").doesNotContain("保密草稿", "内部工单");
    }

    @Test
    void materialCodesStayLocalWhenExplainingShortages() throws Exception {
        Row draft = workflow.execute("factory", new Command("product", null, "保密部件", "工艺", null, null));
        workflow.execute("factory", new Command("component", draft.id(), "PART-009", "微型轴承", 2, null));
        workflow.execute("factory", new Command("publish", draft.id(), null, null, null, null));
        Row lead = workflow.execute(
            "sales",
            new Command("lead", null, "测试订货方", "保密部件", 5, java.math.BigDecimal.TEN)
        );
        workflow.execute("sales", new Command("win", lead.id(), null, null, null, null));
        var reply = api.ask(() -> "manager", new AssistantController.Question("缺料情况？"));
        assertThat(reply.answer()).contains("PART-009 缺 10 件");
        String messages = new ObjectMapper().readTree(request.get()).path("messages").toString();
        assertThat(messages).contains("缺料 1 种").doesNotContain("PART-009", "微型轴承", "保密部件", "测试订货方");
    }

    @Test
    void financialQuestionsStayLocalEvenWithChatEnabled() {
        request.set(null);
        var q = new AssistantController.Question("本月\n毛利与应收？");
        assertThat(api.ask(() -> "viewer", q).answer()).contains("仅经理");
        assertThat(api.ask(() -> "manager", q).mode()).isEqualTo("local");
        assertThat(request.get()).isNull();
    }

    @Test
    void chatReceivesMetricsButNotPersonnelFiles() throws Exception {
        workflow.execute("office", new Command("hire", null, "隐私测试员工", "示例部门", null, null));
        var reply = api.ask(() -> "admin", new AssistantController.Question("库存情况"));
        assertThat(reply.mode()).isEqualTo("spring-ai");
        assertThat(reply.answer()).isEqualTo("库存为零");
        String messages = new ObjectMapper().readTree(request.get()).path("messages").toString();
        assertThat(messages).contains("库存情况", "在库 0 件").doesNotContain("隐私测试员工", "示例部门");
    }
}
