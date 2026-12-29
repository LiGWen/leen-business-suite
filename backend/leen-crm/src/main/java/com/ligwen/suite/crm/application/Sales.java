package com.ligwen.suite.crm.application;

import com.ligwen.suite.crm.domain.Opportunity;
import com.ligwen.suite.crm.repository.SalesRepository;
import com.ligwen.suite.kernel.AccessPolicy;
import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Row;
import org.springframework.stereotype.Service;

/** 商机用例。所有写入参与外层 Workflow 事务，成交状态、合同和审计要么全部提交，要么全部回滚。 */
@Service
record Sales(SalesRepository repository) implements ActionModule {
    @Override
    public void register(Registration actions) {
        actions.bind("lead", this::create);
        actions.bind("follow", this::update);
        actions.bind("win", this::update);
        actions.bind("lose", this::update);
    }

    Row create(Command command, String actor) {
        Opportunity quote;
        try {
            quote = new Opportunity(command.title(), command.detail(), command.units(1, 100000000), command.amount());
        } catch (IllegalArgumentException invalidQuote) {
            throw Command.invalid(invalidQuote.getMessage());
        }
        return repository.create(quote, actor);
    }

    private Row update(Command command, String actor) {
        Row lead = repository.lockOpen(command.id());
        AccessPolicy.requireOwner(lead, actor);
        return switch (command.action()) {
            case "follow" -> repository.follow(lead.id(), command.note(), actor);
            case "lose" -> repository.close(lead, Opportunity.Stage.LOST);
            case "win" -> {
                repository.close(lead, Opportunity.Stage.WON);
                yield repository.convert(lead.id(), actor);
            }
            default -> throw Command.invalid("未知商机操作");
        };
    }
}
