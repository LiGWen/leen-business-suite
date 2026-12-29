package com.ligwen.suite.crm;

import com.ligwen.suite.kernel.AccessPolicy;
import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** 客户跟进与转单。商机仅限原经办或管理员操作；成交后订单进入跨部门履约。 */
@Component
record Sales(Ledger ledger) implements ActionModule {
    @Override
    public void register(Registration actions) {
        actions.bind("lead", this::create);
        actions.bind("follow", this::update);
        actions.bind("win", this::update);
        actions.bind("lose", this::update);
    }

    Row create(Command command, String actor) {
        if (command.note().length() > 120) throw Command.invalid("产品名称最多 120 字");
        return ledger.insert(
            "lead",
            command.requiredTitle(),
            command.detail(),
            command.units(1, 100000000),
            command.money(),
            "跟进中",
            null,
            actor
        );
    }

    Row update(Command command, String actor) {
        Row lead = ledger.lock(command.id(), "lead", "跟进中");
        AccessPolicy.requireOwner(lead, actor);
        return switch (command.action()) {
            case "follow" -> ledger.insert(
                "contact",
                lead.title(),
                command.note(),
                0,
                BigDecimal.ZERO,
                "已跟进",
                lead.id(),
                actor
            );
            case "lose" -> ledger.move(lead, "已流失");
            case "win" -> {
                ledger.move(lead, "已成交");
                yield ledger.insert(
                    "order",
                    lead.title(),
                    lead.detail(),
                    lead.qty(),
                    lead.amount(),
                    "待排产",
                    lead.id(),
                    actor
                );
            }
            default -> throw Command.invalid("未知商机操作");
        };
    }
}
