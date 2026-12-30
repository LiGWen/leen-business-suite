package com.leen.suite.manufacturing;

import com.leen.suite.kernel.ActionModule;
import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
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
            ledger.insert(
                new Ledger.Header("repair", "待维修", null, actor),
                Ledger.Content.units(c.requiredTitle(), c.note(), 0)
            )
        );
        actions.bind("fix", (c, actor) -> ledger.resolve(ledger.lock(c.id(), "repair", "待维修"), "已修复", c.note()));
    }

    Row resource(Command c, String actor) {
        boolean line = c.action().equals("line");
        String kind = line ? "line" : "device",
            status = line ? "可排程" : "监测中";
        ledger.serialize(kind);
        if (
            !ledger.lookup(kind, c.requiredTitle(), status).isEmpty()
        ) throw ManufacturingError.MES_DUPLICATE_NAME.reject("名称已存在");
        return ledger.insert(
            new Ledger.Header(kind, status, null, actor),
            Ledger.Content.units(c.title(), c.note(), c.units(1, 100000000))
        );
    }

    Row readDevice(Command c, String actor) {
        Row device = ledger.lock(c.id(), "device", "监测中");
        int value = c.units(0, Integer.MAX_VALUE);
        boolean alarm = value > device.qty();
        String note = "实测 " + value + " / 上限 " + device.qty() + " · " + device.detail();
        Row reading = ledger.insert(
            new Ledger.Header("reading", alarm ? "超限" : "正常", device.id(), actor),
            Ledger.Content.units(device.title(), note, value)
        );
        if (alarm) ledger.insert(
            new Ledger.Header("repair", "待维修", reading.id(), actor),
            Ledger.Content.units(
                device.title(),
                "采集超限 #" + reading.id() + " · 实测 " + value + " / 上限 " + device.qty(),
                0
            )
        );
        return reading;
    }
}
