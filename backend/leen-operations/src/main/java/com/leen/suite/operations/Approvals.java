package com.leen.suite.operations;

import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import java.math.BigDecimal;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** 费用和采购共用审批流程。双审门槛含本数，已提交的单据不随规则变更而改道。 */
@Component
public class Approvals {

    private final Ledger ledger;

    Approvals(Ledger ledger) {
        this.ledger = ledger;
    }

    Row policy(Command c, String actor) {
        ledger.serialize("policy");
        for (Row previous : ledger.lookup("policy", "双审门槛", "生效中")) ledger.move(previous, "已停用");
        return ledger.insert(
            new Ledger.Header("policy", "生效中", null, actor),
            Ledger.Content.money("双审门槛", c.note(), c.money())
        );
    }

    /** 以提交时的规则决定审批流程；记录保存真实账号，授权判断使用岗位。 */
    public Row submit(Command c, String actor) {
        boolean purchase = c.action().equals("purchase");
        BigDecimal amount = c.money();
        var rules = ledger.lookup("policy", "双审门槛", "生效中");
        boolean dual = !rules.isEmpty() && amount.compareTo(rules.getFirst().amount()) >= 0;
        if (dual && AccessPolicy.isSupervisor(AccessPolicy.roleOf(actor))) throw Command.invalid(
            "双审需经理和管理员分别办理，请由经办岗位发起"
        );
        return ledger.insert(
            new Ledger.Header(
                purchase ? "purchase" : "expense",
                dual ? "待初审" : "待审批",
                rules.isEmpty() ? null : rules.getFirst().id(),
                actor
            ),
            new Ledger.Content(c.requiredTitle(), c.note(), purchase ? c.units(1, 100000000) : 0, amount)
        );
    }

    Row decide(Command c, String actor) {
        String stage = switch (c.action()) {
            case "firstPass", "firstDeny" -> "待初审";
            case "finalPass", "finalDeny" -> "待复核";
            default -> "待审批";
        };
        Row doc = ledger.lock(c.id(), "approval", stage);
        // 审批分工看岗位，禁止自审看真实账号，二者不能互换。
        String role = AccessPolicy.roleOf(actor);
        if (
            !Set.of("expense", "purchase").contains(doc.kind()) ||
            actor.equals(doc.owner()) ||
            (stage.equals("待初审") && !role.equals("manager")) ||
            (stage.equals("待复核") && !role.equals("admin"))
        ) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "审批岗位不符或不能审批自己的单据");
        if (!stage.equals("待审批") && c.note().length() > 140) throw Command.invalid("双审意见请控制在 140 字以内");
        boolean deny = Set.of("deny", "firstDeny", "finalDeny").contains(c.action());
        return ledger.resolve(doc, deny ? "已驳回" : stage.equals("待初审") ? "待复核" : "已通过", c.note());
    }
}
