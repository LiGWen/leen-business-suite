package com.ligwen.suite;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

record Command(String action,Long id,String title,String detail,Integer qty,BigDecimal amount) {
    Command {
        if (action==null) action="";
        title=title==null?"":title.strip();
        detail=detail==null?"":detail.strip();
    }
    static ResponseStatusException invalid(String error) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,error); }
    String requiredTitle() {
        if (title.isBlank() || title.length()>120) throw invalid("名称须为 1 至 120 字");
        return title;
    }
    String note() {
        if (detail.isBlank()) throw invalid("请填写说明或处理意见");
        return detail;
    }
    int units(int min,int max) {
        if (qty==null || qty<min || qty>max) throw invalid("数量须为 "+min+" 至 "+max+" 间的整数");
        return qty;
    }
    BigDecimal money() {
        if (amount==null || amount.signum()<=0 || amount.scale()>2 || amount.compareTo(new BigDecimal("10000000000000"))>=0)
            throw invalid("金额必须为正数，最多两位小数且小于十万亿元");
        return amount;
    }
}

@Service
class Workflow {
    private static final Map<String,List<String>> ACCESS=Map.of(
        "sales",List.of("lead","win","lose"),"factory",List.of("plan","start","report","repair","fix"),
        "warehouse",List.of("receive","ship"),"quality",List.of("inspect","scrap"),
        "office",List.of("hire","leave","purchase","arrive"),"manager",List.of("approve","deny"));
    private final Ledger ledger;
    Workflow(Ledger ledger) { this.ledger=ledger; }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Dashboard dashboard(String actor) { return ledger.read(actor); }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Row execute(String actor, Command c) {
        if (!Sessions.ROLES.contains(actor) || actor.equals("viewer") || !(actor.equals("admin") || c.action().equals("apply")
                || ACCESS.getOrDefault(actor,List.of()).contains(c.action())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"当前角色不能执行此操作");
        if (c.detail().length()>290) throw Command.invalid("说明请控制在 290 字以内");
        var result=switch(c.action()) {
            case "lead" -> ledger.insert("lead",c.requiredTitle(),c.note(),c.units(1,100000000),c.money(),"跟进中",null,actor);
            case "win" -> {
                Row lead=ledger.lock(c.id(),"lead","跟进中");
                ledger.move(lead,"已成交");
                yield ledger.insert("order",lead.title(),lead.detail(),lead.qty(),lead.amount(),"待排产",lead.id(),actor);
            }
            case "lose" -> ledger.move(ledger.lock(c.id(),"lead","跟进中"),"已流失");
            case "plan" -> {
                Row order=ledger.lock(c.id(),"order","待排产");
                ledger.move(order,"已排产");
                yield ledger.insert("work",order.detail().substring(0,Math.min(120,order.detail().length())),"订单 #"+order.id(),order.qty(),BigDecimal.ZERO,"待开工",order.id(),actor);
            }
            case "start" -> ledger.move(ledger.lock(c.id(),"work","待开工"),"生产中");
            case "report" -> split(c,"work","生产中","batch","待检","已完工",actor);
            case "inspect" -> {
                Row batch=ledger.lock(c.id(),"batch","待检");
                int passed=c.units(0,batch.qty());
                if (passed>0) ledger.child(batch,"lot",passed,"待入库",actor);
                if (passed<batch.qty()) ledger.insert("reject",batch.title(),c.note(),batch.qty()-passed,BigDecimal.ZERO,"隔离中",batch.id(),actor);
                yield ledger.move(batch,"已检");
            }
            case "scrap" -> ledger.move(ledger.lock(c.id(),"reject","隔离中"),"已报废");
            case "receive" -> ledger.move(ledger.lock(c.id(),"lot","待入库"),"已入库");
            case "ship" -> split(c,"lot","已入库","shipment","已发货","已发完",actor);
            case "repair" -> ledger.insert("repair",c.requiredTitle(),c.note(),0,BigDecimal.ZERO,"待维修",null,actor);
            case "fix" -> ledger.resolve(ledger.lock(c.id(),"repair","待维修"),"已修复",c.note());
            case "apply" -> ledger.insert("expense",c.requiredTitle(),c.note(),0,c.money(),"待审批",null,actor);
            case "hire" -> ledger.insert("employee",c.requiredTitle(),c.note(),0,BigDecimal.ZERO,"在职",null,actor);
            case "leave" -> ledger.move(ledger.lock(c.id(),"employee","在职"),"已离职");
            case "purchase" -> ledger.insert("purchase",c.requiredTitle(),c.note(),c.units(1,100000000),c.money(),"待审批",null,actor);
            case "approve", "deny" -> {
                Row doc=ledger.lock(c.id(),"approval","待审批");
                if (!Set.of("expense","purchase").contains(doc.kind()) || actor.equals(doc.owner()))
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,"只能审批他人的采购或费用申请");
                yield ledger.resolve(doc,c.action().equals("approve")?"已通过":"已驳回",c.note());
            }
            case "arrive" -> ledger.move(ledger.lock(c.id(),"purchase","已通过"),"已到货");
            default -> throw Command.invalid("未知操作");
        };
        ledger.audit(actor,c,result);
        return result.mask(actor);
    }

    // Lock the parent before calculating the balance; competing partial operations serialize on this row.
    private Row split(Command cmd,String parentKind,String current,String kind,String initial,String finished,String actor) {
        Row parent=ledger.lock(cmd.id(),parentKind,current);
        int balance=ledger.remaining(parent,kind);
        int count=cmd.units(1,balance);
        if (count==balance) ledger.move(parent,finished);
        return ledger.child(parent,kind,count,initial,actor);
    }
}
