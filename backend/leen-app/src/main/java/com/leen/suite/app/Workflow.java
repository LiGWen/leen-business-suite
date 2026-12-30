package com.leen.suite.app;

import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 所有写动作共用此事务。先校验岗位，再由所属模块处理；审计失败时业务变更也回滚。 */
@Service
class Workflow {

    private final Ledger ledger;
    private final ActionRegistry actions;

    private final java.util.List<com.leen.suite.kernel.CommandGuard> guards;

    Workflow(Ledger ledger, ActionRegistry actions, java.util.List<com.leen.suite.kernel.CommandGuard> guards) {
        this.guards = guards;
        this.ledger = ledger;
        this.actions = actions;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Row execute(String actor, Command command) {
        AccessPolicy.requireAction(actor, command.action());
        var custom = AccessPolicy.custom(actor);
        // 按钮与单据分别授权，单据必须同时属于该动作的数据范围。
        if (custom != null && command.id() != null) {
            AccessPolicy.requireTarget(actor, command.action(), ledger.find(command.id()));
        }
        if (command.detail().length() > 290) throw Command.invalid("说明请控制在 290 字以内");
        for (var guard : guards) guard.check(command);
        Row result = actions.dispatch(command, actor);
        // 返工、采购等动作会新建其他菜单的单据；可确认自己刚办的结果，不扩大后续查询范围。
        if (
            custom != null && !actor.equals(result.owner()) && !custom.visible(result)
        ) throw com.leen.suite.kernel.CommonError.FORBIDDEN.reject("结果单据不在授权范围内，请核对关联菜单");
        ledger.audit(actor, command, result);
        if (custom == null) return result.mask(AccessPolicy.roleOf(actor));
        return custom.present(result);
    }
}
