package com.leen.suite.fulfillment;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.kernel.ActionModule;
import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 运输和结单。结单按原订单汇总签收数，覆盖分批发货、返工和补产产生的所有工单。 */
@Component
class Fulfillment implements ActionModule {

    @Override
    public void register(Registration actions) {
        actions.bind("dispatch", this::dispatch);
        actions.bind("sign", (c, actor) ->
            ledger.resolve(ledger.lock(c.id(), "freight", "运输中"), "已签收", c.note())
        );
        actions.bind("closeOrder", (c, actor) -> close(c));
    }

    private final Ledger ledger;
    private final JdbcTemplate db;

    Fulfillment(Ledger ledger, JdbcTemplate db) {
        this.ledger = ledger;
        this.db = db;
    }

    Row dispatch(Command c, String actor) {
        Row shipment = ledger.lock(c.id(), "shipment", "已发货");
        ledger.move(shipment, "已派车");
        return ledger.insert(
            new Ledger.Header("freight", "运输中", shipment.id(), actor),
            Ledger.Content.units(c.requiredTitle(), c.note(), shipment.qty())
        );
    }

    Row close(Command c) {
        Row order = ledger.lock(c.id(), "order", "已排产");
        long signed = db.queryForObject(sql("fulfillment/sum-signed-units"), Long.class, order.id());
        if (signed != order.qty()) throw Command.invalid(
            "本单已签收 " + signed + " / " + order.qty() + " 件，未齐套不能结单"
        );
        return ledger.move(order, "已结单");
    }
}
