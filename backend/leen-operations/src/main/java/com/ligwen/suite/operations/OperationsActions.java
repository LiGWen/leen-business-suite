package com.ligwen.suite.operations;

import com.ligwen.suite.kernel.AccessPolicy;
import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** 运营域负责申请、审批以及人事档案。员工档案变动不会直接修改登录账号。 */
@Component
record OperationsActions(Ledger ledger, Approvals approvals) implements ActionModule {
    @Override
    public void register(Registration actions) {
        actions.bind("policy", approvals::policy);
        actions.bind("disable", this::disable);
        actions.bind("apply", approvals::submit);
        actions.bind("purchase", approvals::submit);
        actions.bind("approve", approvals::decide);
        actions.bind("deny", approvals::decide);
        actions.bind("firstPass", approvals::decide);
        actions.bind("firstDeny", approvals::decide);
        actions.bind("finalPass", approvals::decide);
        actions.bind("finalDeny", approvals::decide);
        actions.bind("hire", this::hire);
        actions.bind("transfer", this::updateEmployee);
        actions.bind("leave", this::updateEmployee);
    }

    private Row disable(Command command, String actor) {
        ledger.serialize("policy");
        return ledger.move(ledger.lock(command.id(), "policy", "生效中"), "已停用");
    }

    private Row hire(Command command, String actor) {
        return ledger.insert(
            "employee",
            command.requiredTitle(),
            command.note(),
            0,
            BigDecimal.ZERO,
            "在职",
            null,
            actor
        );
    }

    private Row updateEmployee(Command command, String actor) {
        Row employee = ledger.lock(command.id(), "employee", "在职");
        AccessPolicy.requireOwner(employee, actor);
        if (command.action().equals("leave")) return ledger.move(employee, "已离职");
        return ledger.insert(
            "transfer",
            employee.title(),
            command.note(),
            0,
            BigDecimal.ZERO,
            "已调岗",
            employee.id(),
            actor
        );
    }
}
