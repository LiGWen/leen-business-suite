package com.ligwen.suite.reporting;

import com.ligwen.suite.kernel.Row;
import com.ligwen.suite.manufacturing.MaterialBalance;
import java.util.*;

/** 经营指标只读取当前账号的工作台快照，不另查数据库。 */
final class DashboardMetrics {

    private DashboardMetrics() {}

    /** 数量按可见记录累计；预留与在库分开，待入库批次不计入库存。 */
    static Map<String, Long> calculate(List<Row> rows, List<MaterialBalance> materials) {
        long onHand = rows
            .stream()
            .filter(r -> r.kind().equals("lot") && !r.status().equals("待入库"))
            .mapToLong(Row::qty)
            .sum();
        Map<String, Long> metrics = new LinkedHashMap<>(
            Map.of(
                "orders",
                rows
                    .stream()
                    .filter(r -> r.kind().equals("order"))
                    .count(),
                "ordered",
                sum(rows, "order"),
                "produced",
                sum(rows, "batch"),
                "passed",
                sum(rows, "lot"),
                "rejected",
                sum(rows, "reject"),
                "stock",
                onHand - sum(rows, "shipment"),
                "shipped",
                sum(rows, "shipment"),
                "openRepairs",
                count(rows, "repair", "待维修"),
                "pending",
                rows
                    .stream()
                    .filter(r -> Set.of("待审批", "待初审", "待复核").contains(r.status()))
                    .count()
            )
        );
        metrics.put("signed", sum(rows, "freight", "已签收"));
        metrics.put("inTransit", sum(rows, "freight", "运输中"));
        metrics.put("shortfall", metrics.get("ordered") - metrics.get("shipped"));
        metrics.put("closed", count(rows, "order", "已结单"));
        metrics.put("lines", count(rows, "line", "可排程"));
        metrics.put("awaitingPlan", count(rows, "order", "待排产"));
        metrics.put("products", count(rows, "product", "已发布"));
        metrics.put("devices", count(rows, "device", "监测中"));
        metrics.put("alarms", count(rows, "reading", "超限"));
        metrics.put("articles", count(rows, "article", "已发布"));
        metrics.put("tickets", count(rows, "ticket", "待解答"));
        metrics.put(
            "review",
            rows
                .stream()
                .filter(r -> r.status().equals("待复核"))
                .count()
        );
        metrics.put("receipts", count(rows, "receipt", "已登记"));
        metrics.put("payments", count(rows, "payment", "已登记"));
        metrics.put(
            "missingCodes",
            materials
                .stream()
                .filter(r -> r.shortage() > 0)
                .count()
        );
        metrics.put("awaitingIssue", count(rows, "work", "待领料"));
        metrics.put("awaitingRaw", count(rows, "raw", "待收料"));
        metrics.put("rework", sum(rows, "reject", "已转返工"));
        return metrics;
    }

    private static long count(List<Row> rows, String kind, String status) {
        return rows
            .stream()
            .filter(r -> kind.equals(r.kind()) && status.equals(r.status()))
            .count();
    }

    private static long sum(List<Row> rows, String kind, String status) {
        return rows
            .stream()
            .filter(r -> kind.equals(r.kind()) && status.equals(r.status()))
            .mapToLong(Row::qty)
            .sum();
    }

    private static long sum(List<Row> rows, String kind) {
        return rows
            .stream()
            .filter(r -> r.kind().equals(kind))
            .mapToLong(Row::qty)
            .sum();
    }
}
