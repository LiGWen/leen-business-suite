package com.leen.suite.manufacturing;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.kernel.Row;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** 读侧只展开生效版本的待排需求。库存与预留读取排产时使用的同一余额视图。 */
public final class MaterialRequirements {

    private MaterialRequirements() {}

    public static List<MaterialBalance> balances(JdbcTemplate db, List<Row> rows) {
        var bom = new BillOfMaterials(db);
        var orders = new HashMap<String, Long>();
        for (Row row : rows) {
            if (row.kind().equals("order") && row.status().equals("待排产")) {
                orders.merge(row.detail(), (long) row.qty(), Long::sum);
            }
        }
        var demand = new TreeMap<String, Long>();
        for (Row row : rows) {
            if (row.kind().equals("product") && row.status().equals("已发布")) {
                long units = orders.getOrDefault(row.title(), 0L);
                bom.parts(row.id()).forEach((code, qty) -> demand.merge(code, units * qty, Long::sum));
            }
        }
        // 已归档产品的剩余库存仍需显示；新产品的缺料也不能因尚无收发流水而漏算。
        var result = new TreeMap<String, MaterialBalance>();
        db.query(sql("manufacturing/read-raw-balances"), rs -> {
            String code = rs.getString("item_name");
            long required = demand.getOrDefault(code, 0L);
            long available = rs.getLong("available");
            result.put(
                code,
                new MaterialBalance(
                    code,
                    required,
                    rs.getLong("on_hand"),
                    rs.getLong("reserved"),
                    available,
                    Math.max(0, required - available)
                )
            );
        });
        demand.forEach((code, required) ->
            result.putIfAbsent(code, new MaterialBalance(code, required, 0, 0, 0, required))
        );
        return List.copyOf(result.values());
    }
}
