package com.ligwen.suite.finance;

import com.ligwen.suite.kernel.AccessPolicy;
import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 登记收付款和工单加工费。订单的履约状态由履约域维护，结算不直接修改订单。 */
@Component
record FinanceActions(Ledger ledger, JdbcTemplate db) implements ActionModule {
    @Override
    public void register(Registration actions) {
        actions.bind("processing", this::processing);
        actions.bind("pay", this::settle);
        actions.bind("collect", this::settle);
    }

    private Row processing(Command command, String actor) {
        Row work = ledger.lock(command.id(), "work", "已完工");
        // 与销售结单争用同一订单锁，防止结转成本之后才写入加工费。
        ledger.lock(work.parentId(), "order", "已排产");
        if (!ledger.children(work.id(), "processing").isEmpty()) {
            throw Command.invalid("该工单已登记加工费");
        }
        return ledger.insert(
            "processing",
            work.title(),
            command.note(),
            0,
            command.money(),
            "已登记",
            work.id(),
            actor
        );
    }

    /** 先锁原单再汇总已收付金额。两笔并发登记不能同时使用同一份未结余额。 */
    private Row settle(Command c, String actor) {
        boolean incoming = c.action().equals("collect");
        String type = incoming ? "receipt" : "payment";
        Row parent = incoming ? ledger.lock(c.id(), "order", "已结单") : ledger.lock(c.id(), "purchase", "已到货");
        if (!incoming) AccessPolicy.requireOwner(parent, actor);
        BigDecimal paid = db.queryForObject(
            "select coalesce(sum(amount),0) from document where parent_id=? and kind=?",
            BigDecimal.class,
            parent.id(),
            type
        );
        BigDecimal due = parent.amount().subtract(paid);
        if (c.money().compareTo(due) > 0) throw Command.invalid("本次金额超过未结余额 " + due.toPlainString() + " 元");
        return ledger.insert(type, parent.title(), c.note(), 0, c.money(), "已登记", parent.id(), actor);
    }
}
