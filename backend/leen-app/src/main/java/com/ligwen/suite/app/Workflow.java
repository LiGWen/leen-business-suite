package com.ligwen.suite.app;

import com.ligwen.suite.kernel.AccessPolicy;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 所有写动作共用此事务。先校验岗位，再由所属模块处理；审计失败时业务变更也回滚。 */
@Service
class Workflow {

    private final Ledger ledger;
    private final ActionRegistry actions;

    Workflow(Ledger ledger, ActionRegistry actions) {
        this.ledger = ledger;
        this.actions = actions;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Row execute(String actor, Command command) {
        AccessPolicy.requireAction(actor, command.action());
        if (command.detail().length() > 290) throw Command.invalid("说明请控制在 290 字以内");
        Row result = actions.dispatch(command, actor);
        ledger.audit(actor, command, result);
        return result.mask(AccessPolicy.roleOf(actor));
    }
}
