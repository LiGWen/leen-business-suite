package com.ligwen.suite.ai;

import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** 知识发布与人工工单只由明确的用户操作写入，模型问答没有写入入口。 */
@Component
record SupportActions(Ledger ledger) implements ActionModule {
    @Override
    public void register(Registration actions) {
        actions.bind("article", (c, actor) -> create(c, actor, "草稿"));
        actions.bind("release", (c, actor) -> ledger.move(ledger.lock(c.id(), "article", "草稿"), "已发布"));
        actions.bind("archive", (c, actor) -> ledger.move(ledger.lock(c.id(), "article", "已发布"), "已归档"));
        actions.bind("ticket", (c, actor) -> create(c, actor, "待解答"));
        actions.bind("reply", (c, actor) ->
            ledger.resolve(ledger.lock(c.id(), "ticket", "待解答"), "已答复", c.note())
        );
    }

    private Row create(Command command, String actor, String status) {
        return ledger.insert(
            command.action(),
            command.requiredTitle(),
            command.note(),
            0,
            BigDecimal.ZERO,
            status,
            null,
            actor
        );
    }
}
