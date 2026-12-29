package com.ligwen.suite.fulfillment;

import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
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
            "freight",
            c.requiredTitle(),
            c.note(),
            shipment.qty(),
            BigDecimal.ZERO,
            "运输中",
            shipment.id(),
            actor
        );
    }

    Row close(Command c) {
        Row order = ledger.lock(c.id(), "order", "已排产");
        long signed = db.queryForObject(
            """
            select coalesce(sum(f.qty),0) from document w
            join document b on b.parent_id=w.id and b.kind='batch'
            join document l on l.parent_id=b.id and l.kind='lot'
            join document s on s.parent_id=l.id and s.kind='shipment'
            join document f on f.parent_id=s.id and f.kind='freight' and f.status='已签收'
            where w.kind='work' and w.parent_id=?""",
            Long.class,
            order.id()
        );
        if (signed != order.qty()) throw Command.invalid(
            "本单已签收 " + signed + " / " + order.qty() + " 件，未齐套不能结单"
        );
        return ledger.move(order, "已结单");
    }
}
