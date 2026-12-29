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
        "sales",List.of("lead","win","lose","closeOrder","reply","follow"),
        "factory",List.of("plan","start","report","repair","fix","replace","product","publish","line","schedule","device","sample","component","assembly"),
        "warehouse",List.of("receive","ship","dispatch","sign","receiveRaw","issue"),"quality",List.of("inspect","scrap","rework"),
        "office",List.of("hire","leave","purchase","arrive","pay","transfer","buyMaterial"),
        "manager",List.of("approve","deny","firstPass","firstDeny","collect","processing","article","release","archive"));
    private final Ledger ledger;
    private final Planning planning;
    private final Fulfillment fulfillment;
    private final Approvals approvals;
    private final Materials materials;
    Workflow(Ledger ledger,Planning planning,Fulfillment fulfillment,Approvals approvals,Materials materials) {
        this.materials=materials;
        this.ledger=ledger; this.planning=planning; this.fulfillment=fulfillment; this.approvals=approvals;
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Dashboard dashboard(String actor) { return ledger.read(actor); }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Row execute(String actor, Command c) {
        if (!Sessions.ROLES.contains(actor) || actor.equals("viewer") || !(actor.equals("admin") || Set.of("apply","ticket").contains(c.action())
                || ACCESS.getOrDefault(actor,List.of()).contains(c.action())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"当前角色不能执行此操作");
        if (c.detail().length()>290) throw Command.invalid("说明请控制在 290 字以内");
        var result=switch(c.action()) {
            case "lead" -> {
                if (c.note().length()>120) throw Command.invalid("产品名称最多 120 字");
                yield ledger.insert("lead",c.requiredTitle(),c.detail(),c.units(1,100000000),c.money(),"跟进中",null,actor);
            }
            case "win" -> {
                Row lead=ledger.lock(c.id(),"lead","跟进中");
                requireOwner(lead,actor);
                ledger.move(lead,"已成交");
                yield ledger.insert("order",lead.title(),lead.detail(),lead.qty(),lead.amount(),"待排产",lead.id(),actor);
            }
            case "lose" -> {
                Row lead=ledger.lock(c.id(),"lead","跟进中");
                requireOwner(lead,actor);
                yield ledger.move(lead,"已流失");
            }
            case "plan","schedule" -> planning.schedule(c,actor,materials);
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
            case "follow" -> {
                Row lead=ledger.lock(c.id(),"lead","跟进中");
                requireOwner(lead,actor);
                yield ledger.insert("contact",lead.title(),c.note(),0,BigDecimal.ZERO,"已跟进",lead.id(),actor);
            }
            case "product" -> planning.product(c,actor);
            case "publish" -> planning.publish(c);
            case "line","device" -> planning.resource(c,actor);
            case "assembly" -> materials.assembly(c,actor);
            case "component" -> materials.component(c,actor);
            case "buyMaterial" -> materials.purchase(c,actor,approvals);
            case "receiveRaw" -> materials.receive(c);
            case "issue" -> materials.issue(c);
            case "sample" -> planning.readDevice(c,actor);
            case "replace","rework" -> materials.recover(c,actor);
            case "dispatch" -> fulfillment.dispatch(c,actor);
            case "sign" -> ledger.resolve(ledger.lock(c.id(),"freight","运输中"),"已签收",c.note());
            case "closeOrder" -> fulfillment.close(c);
            case "processing" -> Finance.processing(ledger,c,actor);
            case "collect","pay" -> fulfillment.settle(c,actor);
            case "hire" -> ledger.insert("employee",c.requiredTitle(),c.note(),0,BigDecimal.ZERO,"在职",null,actor);
            case "transfer" -> {
                Row employee=ledger.lock(c.id(),"employee","在职");
                requireOwner(employee,actor);
                yield ledger.insert("transfer",employee.title(),c.note(),0,BigDecimal.ZERO,"已调岗",employee.id(),actor);
            }
            case "leave" -> {
                Row employee=ledger.lock(c.id(),"employee","在职");
                requireOwner(employee,actor);
                yield ledger.move(employee,"已离职");
            }
            case "policy" -> approvals.policy(c,actor);
            case "disable" -> {
                ledger.serialize("policy");
                yield ledger.move(ledger.lock(c.id(),"policy","生效中"),"已停用");
            }
            case "apply","purchase" -> approvals.submit(c,actor);
            case "approve","deny","firstPass","firstDeny","finalPass","finalDeny" -> approvals.decide(c,actor);
            case "arrive" -> materials.arrive(ledger.lock(c.id(),"purchase","已通过"),actor);
            case "article" -> ledger.insert("article",c.requiredTitle(),c.note(),0,BigDecimal.ZERO,"草稿",null,actor);
            case "release" -> ledger.move(ledger.lock(c.id(),"article","草稿"),"已发布");
            case "archive" -> ledger.move(ledger.lock(c.id(),"article","已发布"),"已归档");
            case "ticket" -> ledger.insert("ticket",c.requiredTitle(),c.note(),0,BigDecimal.ZERO,"待解答",null,actor);
            case "reply" -> ledger.resolve(ledger.lock(c.id(),"ticket","待解答"),"已答复",c.note());
            default -> throw Command.invalid("未知操作");
        };
        ledger.audit(actor,c,result);
        return result.mask(actor);
    }

    static void requireOwner(Row row,String actor) {
        if (!actor.equals("admin") && !actor.equals(row.owner()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"只能操作自己的记录");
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
