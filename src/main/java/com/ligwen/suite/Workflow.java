package com.ligwen.suite;

import java.math.BigDecimal;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 应用层事务入口。每次写操作依次做岗位校验、业务处理、审计和返回值脱敏。 */
@Service
class Workflow {

    private final Ledger ledger;
    private final Planning planning;
    private final Fulfillment fulfillment;
    private final Approvals approvals;
    private final Materials materials;
    private final Sales sales;
    private final Production production;

    Workflow(Ledger ledger, Planning planning, Fulfillment fulfillment, Approvals approvals, Materials materials) {
        this.materials = materials;
        this.ledger = ledger;
        this.planning = planning;
        this.fulfillment = fulfillment;
        this.approvals = approvals;
        this.sales = new Sales(ledger);
        this.production = new Production(ledger);
    }

    /** 数量、分录和单据必须来自同一份数据库快照。 */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Dashboard dashboard(String actor) {
        return ledger.read(actor);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Row execute(String actor, Command command) {
        AccessPolicy.requireAction(actor, command.action());
        if (command.detail().length() > 290) throw Command.invalid("说明请控制在 290 字以内");
        Row result = dispatch(command, actor);
        ledger.audit(actor, command, result);
        return result.mask(AccessPolicy.roleOf(actor));
    }

    /** 按动作名查找实际处理类，所有处理器共享外层事务；失败时连同审计一起回滚。 */
    private Row dispatch(Command c, String actor) {
        return switch (c.action()) {
            // 客户、订单、运输与结算
            case "lead" -> sales.create(c, actor);
            case "win", "lose", "follow" -> sales.update(c, actor);
            case "dispatch" -> fulfillment.dispatch(c, actor);
            case "sign" -> ledger.resolve(ledger.lock(c.id(), "freight", "运输中"), "已签收", c.note());
            case "closeOrder" -> fulfillment.close(c);
            case "processing" -> Finance.processing(ledger, c, actor);
            case "collect", "pay" -> fulfillment.settle(c, actor);
            // 生产、检验和库存
            case "plan", "schedule" -> planning.schedule(c, actor, materials);
            case "start" -> ledger.move(ledger.lock(c.id(), "work", "待开工"), "生产中");
            case "report" -> production.report(c, actor);
            case "inspect" -> production.inspect(c, actor);
            case "scrap" -> ledger.move(ledger.lock(c.id(), "reject", "隔离中"), "已报废");
            case "receive" -> ledger.move(ledger.lock(c.id(), "lot", "待入库"), "已入库");
            case "ship" -> production.ship(c, actor);
            case "replace", "rework" -> materials.recover(c, actor);
            case "receiveRaw" -> materials.receive(c);
            case "issue" -> materials.issue(c);
            // 物料清单、产能与设备
            case "product" -> planning.product(c, actor);
            case "publish" -> planning.publish(c);
            case "line", "device" -> planning.resource(c, actor);
            case "assembly" -> materials.assembly(c, actor);
            case "component" -> materials.component(c, actor);
            case "sample" -> planning.readDevice(c, actor);
            case "repair" -> ledger.insert(
                "repair",
                c.requiredTitle(),
                c.note(),
                0,
                BigDecimal.ZERO,
                "待维修",
                null,
                actor
            );
            case "fix" -> ledger.resolve(ledger.lock(c.id(), "repair", "待维修"), "已修复", c.note());
            // 采购、审批与人事
            case "policy" -> approvals.policy(c, actor);
            case "disable" -> {
                ledger.serialize("policy");
                yield ledger.move(ledger.lock(c.id(), "policy", "生效中"), "已停用");
            }
            case "apply", "purchase" -> approvals.submit(c, actor);
            case "buyMaterial" -> materials.purchase(c, actor, approvals);
            case "approve", "deny", "firstPass", "firstDeny", "finalPass", "finalDeny" -> approvals.decide(c, actor);
            case "arrive" -> materials.arrive(ledger.lock(c.id(), "purchase", "已通过"), actor);
            case "hire" -> ledger.insert(
                "employee",
                c.requiredTitle(),
                c.note(),
                0,
                BigDecimal.ZERO,
                "在职",
                null,
                actor
            );
            case "transfer", "leave" -> updateEmployee(c, actor);
            // 已发布知识和人工客服
            case "article" -> ledger.insert(
                "article",
                c.requiredTitle(),
                c.note(),
                0,
                BigDecimal.ZERO,
                "草稿",
                null,
                actor
            );
            case "release" -> ledger.move(ledger.lock(c.id(), "article", "草稿"), "已发布");
            case "archive" -> ledger.move(ledger.lock(c.id(), "article", "已发布"), "已归档");
            case "ticket" -> ledger.insert(
                "ticket",
                c.requiredTitle(),
                c.note(),
                0,
                BigDecimal.ZERO,
                "待解答",
                null,
                actor
            );
            case "reply" -> ledger.resolve(ledger.lock(c.id(), "ticket", "待解答"), "已答复", c.note());
            default -> throw Command.invalid("未知操作");
        };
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
