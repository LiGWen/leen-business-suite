package com.leen.suite.manufacturing;

import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.kernel.ActionModule;
import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import com.leen.suite.manufacturing.domain.MovementType;
import com.leen.suite.manufacturing.repository.MaterialRepository;
import com.leen.suite.manufacturing.repository.StockLedger;
import com.leen.suite.manufacturing.repository.WorkOrders;
import java.util.*;
import org.springframework.stereotype.Component;

/** 物料按整件收发。子件展开为原料需求，与总装直接用料共用库存，不单独扣半成品。 */
@Component
class Materials implements ActionModule {

    @Override
    public void register(Registration actions) {
        actions.bind("assembly", this::assembly);
        actions.bind("component", this::component);
        actions.bind("buyMaterial", this::purchase);
        actions.bind("arrive", (c, actor) -> arrive(ledger.lock(c.id(), "purchase", "已通过"), actor));
        actions.bind("receiveRaw", this::receive);
        actions.bind("issue", this::issue);
        actions.bind("replace", this::recover);
        actions.bind("rework", this::recover);
    }

    private final PurchaseRequest approvals;

    private final WorkOrders workOrders;
    private final StockLedger stock;
    private final Ledger ledger;
    private final MaterialRepository catalog;

    Materials(
        Ledger ledger,
        MaterialRepository catalog,
        WorkOrders workOrders,
        StockLedger stock,
        PurchaseRequest approvals
    ) {
        this.approvals = approvals;
        this.ledger = ledger;
        this.catalog = catalog;
        this.workOrders = workOrders;
        this.stock = stock;
    }

    Row component(Command c, String actor) {
        Row draft = ledger.lock(c.id(), "product", "草稿");
        String code = c.requiredTitle().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9][A-Z0-9_-]{0,39}")) throw ManufacturingError.MES_MATERIAL_RULE.reject(
            "物料编码限 1–40 位字母、数字、横线或下划线，以字母或数字开头"
        );
        if (
            ledger
                .children(draft.id(), "component")
                .stream()
                .anyMatch(r -> code.equals(r.title()))
        ) throw ManufacturingError.MES_MATERIAL_RULE.reject("同一版本不能重复添加物料编码");
        return ledger.insert(
            new Ledger.Header("component", "草稿用料", draft.id(), actor),
            Ledger.Content.units(code, c.note(), c.units(1, 1000000))
        );
    }

    Row assembly(Command c, String actor) {
        ledger.serialize("product");
        Row draft = ledger.lock(c.id(), "product", "草稿");
        long id;
        try {
            id = Long.parseLong(c.requiredTitle());
        } catch (NumberFormatException e) {
            throw ManufacturingError.MES_MATERIAL_RULE.reject("请选择已发布子件版本");
        }
        Row child = ledger.lock(id, "product", "已发布");
        AccessPolicy.requireTarget(actor, c.action(), child);
        if (
            ledger
                .children(draft.id(), "assembly")
                .stream()
                .anyMatch(r -> child.title().equals(r.title()))
        ) throw ManufacturingError.MES_MATERIAL_RULE.reject("同一版本不能重复引用同名子件");
        Row line = ledger.insert(
            new Ledger.Header("assembly", "草稿用料", draft.id(), actor),
            Ledger.Content.units(child.title(), "固定版本 #" + id + " · V" + child.qty(), c.units(1, 1000000))
        );
        catalog.attach(line.id(), id);
        // 在同一事务内试展开；循环引用或超量会连同刚写入的版本关系一起回滚。
        new BillOfMaterials(catalog.parts()).parts(draft.id());
        return line;
    }

    Row purchase(Command c, String actor) {
        Row part = ledger.lock(c.id(), "component", "已启用");
        var order = new Command("purchase", null, c.requiredTitle(), part.title(), c.qty(), c.amount());
        Row purchase = approvals.submit(order, actor);
        catalog.bindPurchase(purchase.id(), part.id());
        return purchase;
    }

    Row arrive(Row purchase, String actor) {
        AccessPolicy.requireOwner(purchase, actor);
        String code = catalog.materialCode(purchase.id());
        if (code != null) ledger.insert(
            new Ledger.Header("raw", "待收料", purchase.id(), actor),
            Ledger.Content.units(code, "采购到货 #" + purchase.id(), purchase.qty())
        );
        return ledger.move(purchase, "已到货");
    }

    Row receive(Command c, String actor) {
        ledger.serialize("materials");
        Row batch = ledger.move(ledger.lock(c.id(), "raw", "待收料"), "已收料");
        stock.post(batch, MovementType.RAW_IN, actor);
        return batch;
    }

    Row issue(Command c, String actor) {
        Row work = ledger.lock(c.id(), "work", "待领料");
        ledger.serialize("materials");
        var parts = ledger.children(work.id(), "allocation");
        if (parts.isEmpty()) throw ManufacturingError.MES_MATERIAL_RULE.reject("工单没有预留明细");
        for (Row part : parts) {
            stock.post(ledger.move(part, "已领用"), MovementType.RAW_OUT, actor);
        }
        return ledger.move(work, "待开工");
    }

    /** 手工与自动排产都要预留整套原料。任一编码不足，外层事务回滚工单、日历和其他预留。 */
    Row reserve(Row work, Long revision, Long reject, boolean rework, String actor) {
        if (revision == null) return work;
        var parts = new BillOfMaterials(catalog.parts()).parts(revision);
        if (parts.isEmpty()) return work;
        catalog.bindRecipe(work.id(), revision, reject);
        // 返工复用隔离品，只保留原版本以备后续补产，不重复预留或领用新料。
        if (rework) return work;
        ledger.serialize("materials");
        for (var part : parts.entrySet()) {
            String code = part.getKey();
            long required = (long) work.qty() * part.getValue();
            if (required > Integer.MAX_VALUE) throw ManufacturingError.MES_MATERIAL_RULE.reject(
                "单项用料数量过大，请拆分订单"
            );
            long available = stock.availableRaw(code);
            if (available < required) throw ManufacturingError.MES_INSUFFICIENT_STOCK.reject(
                code + " 需 " + required + "，可用 " + available + "，缺 " + (required - available) + "。请先收料"
            );
            ledger.insert(
                new Ledger.Header("allocation", "已预留", work.id(), actor),
                Ledger.Content.units(code, "工单 #" + work.id() + " · 产品版本 #" + revision, (int) required)
            );
        }
        return ledger.move(work, "待领料");
    }

    /** 没有结构化清单的历史工单保留原流程。返工与补产沿用原工单版本，不能套用当天新版。 */
    Row recover(Command c, String actor) {
        boolean rework = c.action().equals("rework");
        Row reject = ledger.lock(c.id(), "reject", rework ? "隔离中" : "已报废");
        Row original = ledger.find(ledger.find(reject.parentId()).parentId());
        Long revision = catalog.revision(original.id());
        String mode = rework ? "返工" : "补产";
        ledger.move(reject, "已转" + mode);
        Row work = workOrders.create(
            original.title(),
            "订单 #" + original.parentId() + " · " + mode + "自隔离单 #" + reject.id(),
            reject.qty(),

            original.parentId(),
            actor
        );
        return reserve(work, revision, reject.id(), rework, actor);
    }
}
