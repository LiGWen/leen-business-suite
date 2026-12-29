package com.ligwen.suite;

import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** All commands run inside Workflow's transaction. Work, including replacements, belongs to the sales order. */
@Component
class Fulfillment {
    private final Ledger ledger;
    private final JdbcTemplate db;
    Fulfillment(Ledger ledger, JdbcTemplate db) { this.ledger=ledger; this.db=db; }

    Row replace(Command c,String actor) {
        Row scrap=ledger.lock(c.id(),"reject","已报废");
        Row batch=ledger.find(scrap.parentId());
        Row original=ledger.find(batch.parentId());
        ledger.move(scrap,"已转补产");
        return ledger.insert("work",original.title(),"订单 #"+original.parentId()+" · 补产自隔离单 #"+scrap.id(),
            scrap.qty(),BigDecimal.ZERO,"待开工",original.parentId(),actor);
    }

    Row dispatch(Command c,String actor) {
        Row shipment=ledger.lock(c.id(),"shipment","已发货");
        ledger.move(shipment,"已派车");
        return ledger.insert("freight",c.requiredTitle(),c.note(),shipment.qty(),BigDecimal.ZERO,"运输中",shipment.id(),actor);
    }

    Row close(Command c) {
        Row order=ledger.lock(c.id(),"order","已排产");
        long signed=db.queryForObject("""
            select coalesce(sum(f.qty),0) from document w
            join document b on b.parent_id=w.id and b.kind='batch'
            join document l on l.parent_id=b.id and l.kind='lot'
            join document s on s.parent_id=l.id and s.kind='shipment'
            join document f on f.parent_id=s.id and f.kind='freight' and f.status='已签收'
            where w.kind='work' and w.parent_id=?""",Long.class,order.id());
        if (signed!=order.qty()) throw Command.invalid("本单已签收 "+signed+" / "+order.qty()+" 件，未齐套不能结单");
        return ledger.move(order,"已结单");
    }

    Row settle(Command c,String actor) {
        boolean incoming=c.action().equals("collect");
        String type=incoming ? "receipt" : "payment";
        Row parent=incoming ? ledger.lock(c.id(),"order","已结单") : ledger.lock(c.id(),"purchase","已到货");
        if (!incoming) Workflow.requireOwner(parent,actor);
        BigDecimal paid=db.queryForObject("select coalesce(sum(amount),0) from document where parent_id=? and kind=?",
            BigDecimal.class,parent.id(),type);
        BigDecimal due=parent.amount().subtract(paid);
        if (c.money().compareTo(due)>0) throw Command.invalid("本次金额超过未结余额 "+due.toPlainString()+" 元");
        return ledger.insert(type,parent.title(),c.note(),0,c.money(),"已登记",parent.id(),actor);
    }
}
