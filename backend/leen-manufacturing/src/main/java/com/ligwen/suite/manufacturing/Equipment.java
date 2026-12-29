package com.ligwen.suite.manufacturing;

import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** 产线、设备采样与维修。超限读数和由它生成的维修单不可分开提交。 */
@Component
record Equipment(Ledger ledger) implements ActionModule {
    @Override
    public void register(Registration actions) {
        actions.bind("line", this::resource);
        actions.bind("device", this::resource);
        actions.bind("sample", this::readDevice);
        actions.bind("repair", (c, actor) ->
            ledger.insert("repair", c.requiredTitle(), c.note(), 0, BigDecimal.ZERO, "待维修", null, actor)
        );
        actions.bind("fix", (c, actor) -> ledger.resolve(ledger.lock(c.id(), "repair", "待维修"), "已修复", c.note()));
    }

    Row resource(Command c, String actor) {
        boolean line = c.action().equals("line");
        String kind = line ? "line" : "device",
            status = line ? "可排程" : "监测中";
        ledger.serialize(kind);
        if (!ledger.lookup(kind, c.requiredTitle(), status).isEmpty()) throw Command.invalid("名称已存在");
        return ledger.insert(kind, c.title(), c.note(), c.units(1, 100000000), BigDecimal.ZERO, status, null, actor);
    }

    Row readDevice(Command c, String actor) {
        Row device = ledger.lock(c.id(), "device", "监测中");
        int value = c.units(0, Integer.MAX_VALUE);
        boolean alarm = value > device.qty();
        String note = "实测 " + value + " / 上限 " + device.qty() + " · " + device.detail();
        Row reading = ledger.insert(
            "reading",
            device.title(),
            note,
            value,
            BigDecimal.ZERO,
            alarm ? "超限" : "正常",
            device.id(),
            actor
        );
        if (alarm) ledger.insert(
            "repair",
            device.title(),
            "采集超限 #" + reading.id() + " · 实测 " + value + " / 上限 " + device.qty(),
            0,
            BigDecimal.ZERO,
            "待维修",
            reading.id(),
            actor
        );
        return reading;
    }
}
