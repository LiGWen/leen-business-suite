package com.ligwen.suite;

import java.math.BigDecimal;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class Approvals {
    private final Ledger ledger;
    Approvals(Ledger ledger) { this.ledger=ledger; }

    Row policy(Command c,String actor) {
        ledger.serialize("policy");
        for (Row previous:ledger.lookup("policy","双审门槛","生效中")) ledger.move(previous,"已停用");
        return ledger.insert("policy","双审门槛",c.note(),0,c.money(),"生效中",null,actor);
    }

    Row submit(Command c,String actor) {
        boolean purchase=c.action().equals("purchase");
        BigDecimal amount=c.money();
        var rules=ledger.lookup("policy","双审门槛","生效中");
        boolean dual=!rules.isEmpty() && amount.compareTo(rules.getFirst().amount())>=0;
        if (dual && Set.of("admin","manager").contains(actor))
            throw Command.invalid("双审需经理和管理员分别办理，请由经办岗位发起");
        return ledger.insert(purchase?"purchase":"expense",c.requiredTitle(),c.note(),purchase?c.units(1,100000000):0,
            amount,dual?"待初审":"待审批",rules.isEmpty()?null:rules.getFirst().id(),actor);
    }

    Row decide(Command c,String actor) {
        String stage=switch(c.action()) {
            case "firstPass","firstDeny" -> "待初审";
            case "finalPass","finalDeny" -> "待复核";
            default -> "待审批";
        };
        Row doc=ledger.lock(c.id(),"approval",stage);
        if (!Set.of("expense","purchase").contains(doc.kind()) || actor.equals(doc.owner())
                || (stage.equals("待初审") && !actor.equals("manager"))
                || (stage.equals("待复核") && !actor.equals("admin")))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"审批岗位不符或不能审批自己的单据");
        if (!stage.equals("待审批") && c.note().length()>140) throw Command.invalid("双审意见请控制在 140 字以内");
        boolean deny=Set.of("deny","firstDeny","finalDeny").contains(c.action());
        return ledger.resolve(doc,deny?"已驳回":stage.equals("待初审")?"待复核":"已通过",c.note());
    }
}
