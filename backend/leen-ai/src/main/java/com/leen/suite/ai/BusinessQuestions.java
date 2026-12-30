package com.leen.suite.ai;

import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.reporting.DashboardQuery;
import com.leen.suite.reporting.ManagementSummary;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/** 先完成可见性过滤与本地财务分流，再构建经营问数提示；网络请求在数据库事务之外。 */
@Service
record BusinessQuestions(DashboardQuery query, ObjectProvider<ChatModel> models) {
    private static final java.util.regex.Pattern FINANCE_TERMS = java.util.regex.Pattern.compile(
        "应收|应付|毛利|成本|收付净额|加工费|财务"
    );

    Answer ask(String actor, String q) {
        if (q == null || q.isBlank() || q.length() > 300) throw QuestionError.AI_INVALID_QUESTION.reject(
            "请输入 1 至 300 字的问题"
        );
        var dashboard = query.read(actor);
        // 财务问数在构造模型请求前分流，避免把金额或提问发送到外部服务。
        if (FINANCE_TERMS.matcher(KnowledgeSearch.normalize(q)).find()) return new Answer(
            ManagementSummary.finance(dashboard),
            "local"
        );
        // 问数权限不能借助其他角色更宽的菜单范围读取明细或汇总。
        var custom = AccessPolicy.custom(actor);
        if (custom != null) {
            var owners = custom.owners("action:ask");
            var records = dashboard
                .records()
                .stream()
                .filter(row -> owners.permits(row.owner()))
                .toList();
            long orders = records
                .stream()
                .filter(row -> row.kind().equals("order"))
                .count();
            long shipped = records
                .stream()
                .filter(row -> row.kind().equals("shipment"))
                .mapToLong(row -> row.qty())
                .sum();
            return new Answer(
                "问数授权范围内：订单 %d 笔，累计发货 %d 件。全厂库存、缺料与成本不在本次统计范围。".formatted(
                    orders,
                    shipped
                ),
                "local"
            );
        }
        Map<String, Long> m = dashboard.metrics();
        String materials =
            "待排订单按已发布的结构化清单计算，缺料 %d 种；待收料 %d 批，待领料 %d 单，累计转返工 %d 件。".formatted(
                m.get("missingCodes"),
                m.get("awaitingRaw"),
                m.get("awaitingIssue"),
                m.get("rework")
            );
        String summary =
            "累计订单 %d 笔、订购 %d 件；报工 %d 件，待检 %d 件，合格 %d 件，不合格 %d 件；已发 %d 件，在库 %d 件；待维修 %d 项，可见待审批 %d 项；已签收 %d 件、在途 %d 件、已结单 %d 笔。".formatted(
                m.get("orders"),
                m.get("ordered"),
                m.get("produced"),
                m.get("produced") - m.get("passed") - m.get("rejected"),
                m.get("passed"),
                m.get("rejected"),
                m.get("shipped"),
                m.get("stock"),
                m.get("openRepairs"),
                m.get("pending"),
                m.get("signed"),
                m.get("inTransit"),
                m.get("closed")
            ) + materials;
        String shortages = ManagementSummary.shortages(dashboard);
        boolean asksMaterials = q.contains("缺料") || q.contains("原料") || q.contains("物料") || q.contains("领料");
        String localDetails = asksMaterials && !shortages.isBlank() ? " 缺口（前 10 项）：" + shortages + "。" : "";
        var model = models.getIfAvailable();
        if (model != null) {
            try {
                String answer = ChatClient.create(model)
                    .prompt()
                    .system(
                        "只依据以下当前可见的累计指标用中文回答。无法推断时说明缺少数据，勿编造明细或声称执行了操作。" +
                            summary
                    )
                    .user(q)
                    .call()
                    .content();
                if (answer != null && !answer.isBlank()) return new Answer(answer + localDetails, "spring-ai");
            } catch (RuntimeException unavailable) {
                return new Answer("模型服务暂不可用，以下为本地统计：" + summary + localDetails, "local");
            }
        }
        if (asksMaterials) return new Answer(materials + localDetails, "local");
        if (q.contains("良率") || q.contains("合格率")) {
            long inspected = m.get("passed") + m.get("rejected");
            return new Answer(
                inspected == 0
                    ? "还没有已检批次。"
                    : "合格率 %.2f%%，按合格数 / 已检数计算。".formatted((100.0 * m.get("passed")) / inspected),
                "local"
            );
        }
        if (q.contains("库存") || q.contains("出库")) return new Answer(
            "库存 %d 件，累计出库 %d 件。待入库和隔离品不计入库存。".formatted(m.get("stock"), m.get("shipped")),
            "local"
        );
        return new Answer(summary, "local");
    }
}
