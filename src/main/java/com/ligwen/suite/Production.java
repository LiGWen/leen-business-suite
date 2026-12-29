package com.ligwen.suite;

import java.math.BigDecimal;

/** 从开工到发货的实物流转。质检和分批操作都以原单为数量上限。 */
record Production(Ledger ledger) {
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

    Row ship(Command command, String actor) {
        Row lot = ledger.lock(command.id(), "lot", "已入库");
        return split(lot, command, actor, "shipment", "已发货", "已发完");
    }

    /** 调用前先锁父单，再查余额。并发报工或出库不能各自按同一份旧余额扣减。 */
    private Row split(Row parent, Command command, String actor, String childKind, String initial, String finished) {
        int balance = ledger.remaining(parent, childKind);
        int count = command.units(1, balance);
        if (count == balance) ledger.move(parent, finished);
        return ledger.child(parent, childKind, count, initial, actor);
    }
}
