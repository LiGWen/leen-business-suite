package com.ligwen.suite;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

record MaterialBalance(String code, long demand, long onHand, long reserved, long available, long shortage) {}

/** 物料按整件收发。子件展开为原料需求，与总装直接用料共用库存，不单独扣半成品。 */
@Component
class Materials {

    private final Ledger ledger;
    private final JdbcTemplate db;

    Materials(Ledger ledger, JdbcTemplate db) {
        this.ledger = ledger;
        this.db = db;
    }

    Row component(Command c, String actor) {
        Row draft = ledger.lock(c.id(), "product", "草稿");
        String code = c.requiredTitle().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9][A-Z0-9_-]{0,39}")) throw Command.invalid(
            "物料编码限 1–40 位字母、数字、横线或下划线，以字母或数字开头"
        );
        if (
            ledger
                .children(draft.id(), "component")
                .stream()
                .anyMatch(r -> code.equals(r.title()))
        ) throw Command.invalid("同一版本不能重复添加物料编码");
        return ledger.insert(
            "component",
            code,
            c.note(),
            c.units(1, 1000000),
            BigDecimal.ZERO,
            "草稿用料",
            draft.id(),
            actor
        );
    }

    Row assembly(Command c, String actor) {
        ledger.serialize("product");
        Row draft = ledger.lock(c.id(), "product", "草稿");
        long id;
        try {
            id = Long.parseLong(c.requiredTitle());
        } catch (NumberFormatException e) {
            throw Command.invalid("请选择已发布子件版本");
        }
        Row child = ledger.lock(id, "product", "已发布");
        if (
            ledger
                .children(draft.id(), "assembly")
                .stream()
                .anyMatch(r -> child.title().equals(r.title()))
        ) throw Command.invalid("同一版本不能重复引用同名子件");
        Row line = ledger.insert(
            "assembly",
            child.title(),
            "固定版本 #" + id + " · V" + child.qty(),
            c.units(1, 1000000),
            BigDecimal.ZERO,
            "草稿用料",
            draft.id(),
            actor
        );
        db.update("insert into bom_link(assembly_id,revision_id) values(?,?)", line.id(), id);
        // 在同一事务内试展开；循环引用或超量会连同刚写入的版本关系一起回滚。
        new BillOfMaterials(db).parts(draft.id());
        return line;
    }

    Row purchase(Command c, String actor, Approvals approvals) {
        Row part = ledger.lock(c.id(), "component", "已启用");
        var order = new Command("purchase", null, c.requiredTitle(), part.title(), c.qty(), c.amount());
        Row purchase = approvals.submit(order, actor);
        db.update("insert into material_purchase(purchase_id,component_id) values(?,?)", purchase.id(), part.id());
        return purchase;
    }

    Row arrive(Row purchase, String actor) {
        AccessPolicy.requireOwner(purchase, actor);
        var codes = db.queryForList(
            """
            select d.title from document d join material_purchase p on d.id=p.component_id
            where p.purchase_id=?""",
            String.class,
            purchase.id()
        );
        if (!codes.isEmpty()) ledger.insert(
            "raw",
            codes.getFirst(),
            "采购到货 #" + purchase.id(),
            purchase.qty(),
            BigDecimal.ZERO,
            "待收料",
            purchase.id(),
            actor
        );
        return ledger.move(purchase, "已到货");
    }

    Row receive(Command c) {
        ledger.serialize("materials");
        return ledger.move(ledger.lock(c.id(), "raw", "待收料"), "已收料");
    }

    Row issue(Command c) {
        Row work = ledger.lock(c.id(), "work", "待领料");
        ledger.serialize("materials");
        var parts = ledger.children(work.id(), "allocation");
        if (parts.isEmpty()) throw Command.invalid("工单没有预留明细");
        for (Row part : parts) ledger.move(part, "已领用");
        return ledger.move(work, "待开工");
    }

    /** 手工与自动排产都要预留整套原料。任一编码不足，外层事务回滚工单、日历和其他预留。 */
    Row reserve(Row work, Long revision, Long reject, boolean rework, String actor) {
        if (revision == null) return work;
        var parts = new BillOfMaterials(db).parts(revision);
        if (parts.isEmpty()) return work;
        db.update(
            "insert into work_recipe(work_id,product_id,source_reject) values(?,?,?)",
            work.id(),
            revision,
            reject
        );
        // 返工复用隔离品，只保留原版本以备后续补产，不重复预留或领用新料。
        if (rework) return work;
        ledger.serialize("materials");
        for (var part : parts.entrySet()) {
            String code = part.getKey();
            long required = (long) work.qty() * part.getValue();
            if (required > Integer.MAX_VALUE) throw Command.invalid("单项用料数量过大，请拆分订单");
            long available = db.queryForObject(
                """
                select coalesce(sum(case when kind='raw' then qty else -qty end),0) from document
                where title=? and ((kind='raw' and status='已收料') or kind='allocation')""",
                Long.class,
                code
            );
            if (available < required) throw Command.invalid(
                code + " 需 " + required + "，可用 " + available + "，缺 " + (required - available) + "。请先收料"
            );
            ledger.insert(
                "allocation",
                code,
                "工单 #" + work.id() + " · 产品版本 #" + revision,
                (int) required,
                BigDecimal.ZERO,
                "已预留",
                work.id(),
                actor
            );
        }
        return ledger.move(work, "待领料");
    }

    /** 没有结构化清单的历史工单保留原流程。返工与补产沿用原工单版本，不能套用当天新版。 */
    Row recover(Command c, String actor) {
        boolean rework = c.action().equals("rework");
        Row reject = ledger.lock(c.id(), "reject", rework ? "隔离中" : "已报废");
        Row original = ledger.find(ledger.find(reject.parentId()).parentId());
        var versions = db.queryForList("select product_id from work_recipe where work_id=?", Long.class, original.id());
        String mode = rework ? "返工" : "补产";
        ledger.move(reject, "已转" + mode);
        Row work = ledger.insert(
            "work",
            original.title(),
            "订单 #" + original.parentId() + " · " + mode + "自隔离单 #" + reject.id(),
            reject.qty(),
            BigDecimal.ZERO,
            "待开工",
            original.parentId(),
            actor
        );
        return reserve(work, versions.isEmpty() ? null : versions.getFirst(), reject.id(), rework, actor);
    }

    private static class Totals {

        long demand, received, reserved, issued;

        MaterialBalance balance(String code) {
            long onHand = received - issued,
                available = onHand - reserved;
            return new MaterialBalance(code, demand, onHand, reserved, available, Math.max(0, demand - available));
        }
    }

    static List<MaterialBalance> balances(List<Row> rows, BillOfMaterials bom) {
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
