package com.leen.suite.manufacturing;

import com.leen.suite.kernel.Row;
import com.leen.suite.manufacturing.repository.MaterialRepository;
import com.leen.suite.manufacturing.repository.StockLedger;
import java.util.*;
import org.springframework.stereotype.Service;

/** 读侧只展开生效版本的待排需求。库存与预留读取排产时使用的同一余额视图。 */
@Service
public class MaterialRequirements {

    private final MaterialRepository materials;
    private final StockLedger stock;

    MaterialRequirements(MaterialRepository materials, StockLedger stock) {
        this.materials = materials;
        this.stock = stock;
    }

    public List<MaterialBalance> balances(List<Row> rows) {
        var bom = new BillOfMaterials(materials.parts());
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
        for (var balance : stock.balances()) {
            String code = balance.code();
            long required = demand.getOrDefault(code, 0L);
            result.put(
                code,
                new MaterialBalance(
                    code,
                    required,
                    balance.onHand(),
                    balance.reserved(),
                    balance.available(),
                    Math.max(0, required - balance.available())
                )
            );
        }
        demand.forEach((code, required) ->
            result.putIfAbsent(code, new MaterialBalance(code, required, 0, 0, 0, required))
        );
        return List.copyOf(result.values());
    }
}
