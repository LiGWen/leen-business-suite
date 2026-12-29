package com.ligwen.suite.manufacturing;

import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import com.ligwen.suite.manufacturing.domain.MovementType;
import com.ligwen.suite.manufacturing.repository.StockLedger;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** 从开工到发货的实物流转。质检和分批操作都以原单为数量上限。 */
@Component
record Production(Ledger ledger, StockLedger stock) implements ActionModule {
    @Override
    public void register(Registration actions) {
        actions.bind("start", (c, actor) -> ledger.move(ledger.lock(c.id(), "work", "待开工"), "生产中"));
        actions.bind("report", this::report);
        actions.bind("inspect", this::inspect);
        actions.bind("scrap", (c, actor) -> ledger.move(ledger.lock(c.id(), "reject", "隔离中"), "已报废"));
        actions.bind("receive", this::receive);
        actions.bind("ship", this::ship);
    }

    Row inspect(Command command, String actor) {
        Row batch = ledger.lock(command.id(), "batch", "待检");
        int passed = command.units(0, batch.qty());
        int rejected = batch.qty() - passed;
        if (passed > 0) ledger.child(batch, "lot", passed, "待入库", actor);
        if (rejected > 0) ledger.insert(
            "reject",
            batch.title(),
            command.note(),
            rejected,
            BigDecimal.ZERO,
            "隔离中",
            batch.id(),
            actor
        );
        return ledger.move(batch, "已检");
    }

    Row report(Command command, String actor) {
        Row work = ledger.lock(command.id(), "work", "生产中");
        return split(work, command, actor, "batch", "待检", "已完工");
    }

    private Row receive(Command command, String actor) {
        Row lot = ledger.move(ledger.lock(command.id(), "lot", "待入库"), "已入库");
        stock.post(lot, MovementType.FINISHED_IN, actor);
        return lot;
    }

    Row ship(Command command, String actor) {
        Row lot = ledger.lock(command.id(), "lot", "已入库");
        Row shipment = split(lot, command, actor, "shipment", "已发货", "已发完");
        stock.post(shipment, MovementType.FINISHED_OUT, actor);
        return shipment;
    }

    /** 调用前先锁父单，再查余额。并发报工或出库不能各自按同一份旧余额扣减。 */
    private Row split(Row parent, Command command, String actor, String childKind, String initial, String finished) {
        int balance = ledger.remaining(parent, childKind);
        int count = command.units(1, balance);
        if (count == balance) ledger.move(parent, finished);
        return ledger.child(parent, childKind, count, initial, actor);
    }
}
