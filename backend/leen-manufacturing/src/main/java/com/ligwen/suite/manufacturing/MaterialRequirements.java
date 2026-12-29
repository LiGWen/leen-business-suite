package com.ligwen.suite.manufacturing;

import com.ligwen.suite.kernel.Row;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** 读侧按已发布的清单展开待排订单；同编码汇总需求，不改变实际预留。 */
public final class MaterialRequirements {

    private MaterialRequirements() {}

    private static class Totals {

        long demand, received, reserved, issued;

        MaterialBalance balance(String code) {
            long onHand = received - issued,
                available = onHand - reserved;
            return new MaterialBalance(code, demand, onHand, reserved, available, Math.max(0, demand - available));
        }
    }

    public static List<MaterialBalance> balances(JdbcTemplate db, List<Row> rows) {
        var bom = new BillOfMaterials(db);
        var demand = new HashMap<String, Long>();
        for (Row row : rows) {
            if (row.kind().equals("order") && row.status().equals("待排产")) demand.merge(
                row.detail(),
                (long) row.qty(),
                Long::sum
            );
        }
        var inventory = new TreeMap<String, Totals>();
        for (Row row : rows) {
            if (row.kind().equals("product") && row.status().equals("已发布")) {
                long units = demand.getOrDefault(row.title(), 0L);
                bom.parts(row.id()).forEach(
                    (code, qty) -> inventory.computeIfAbsent(code, k -> new Totals()).demand += units * qty
                );
            } else if (row.kind().equals("raw") && row.status().equals("已收料")) {
                inventory.computeIfAbsent(row.title(), k -> new Totals()).received += row.qty();
            } else if (row.kind().equals("allocation")) {
                var item = inventory.computeIfAbsent(row.title(), k -> new Totals());
                if (row.status().equals("已预留")) item.reserved += row.qty();
                else item.issued += row.qty();
            }
        }
        return inventory
            .entrySet()
            .stream()
            .map(e -> e.getValue().balance(e.getKey()))
            .toList();
    }
}
