package com.leen.suite.crm.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.leen.suite.crm.domain.Opportunity;
import com.leen.suite.crm.repository.SalesRepository;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import org.springframework.stereotype.Repository;

@Repository
class MybatisSalesRepository implements SalesRepository {

    private final Ledger ledger;
    private final CustomerMapper customers;
    private final OpportunityMapper opportunities;
    private final FollowUpMapper followUps;

    MybatisSalesRepository(
        Ledger ledger,
        CustomerMapper customers,
        OpportunityMapper opportunities,
        FollowUpMapper followUps
    ) {
        this.ledger = ledger;
        this.customers = customers;
        this.opportunities = opportunities;
        this.followUps = followUps;
    }

    @Override
    public Row create(Opportunity quote, String actor) {
        long customerId = customer(actor, quote.customer());
        long id = ledger.open(new Ledger.Header("lead", Opportunity.Stage.OPEN.label(), null, actor), "");
        opportunities.insert(
            new OpportunityMapper.Quote(id, customerId, quote.product(), quote.units(), quote.amount())
        );
        return ledger.find(id);
    }

    /** 命中已有档案时不写库；首次建档以销售账号和客户全名的唯一约束为准。 */
    private long customer(String actor, String name) {
        var key = Wrappers.lambdaQuery(CustomerEntity.class)
            .select(CustomerEntity::getId)
            .eq(CustomerEntity::getAccountOwner, actor)
            .eq(CustomerEntity::getCustomerName, name);
        var existing = customers.selectOne(key);
        if (existing != null) return existing.getId();

        var created = new CustomerEntity(actor, name);
        if (customers.insertIfAbsent(created) == 1) return created.getId();

        // 另一笔商机先建了档案。READ_COMMITTED 下用新语句读取已提交的编号，不能重放整个业务动作。
        var concurrent = customers.selectOne(key);
        if (concurrent == null) throw new IllegalStateException("客户建档冲突后未找到对应档案");
        return concurrent.getId();
    }

    @Override
    public Row lockOpen(Long id) {
        return ledger.lock(id, "lead", Opportunity.Stage.OPEN.label());
    }

    @Override
    public Row follow(long id, String note, String actor) {
        long contact = ledger.open(new Ledger.Header("contact", "已跟进", id, actor), "");
        followUps.insert(new FollowUpMapper.FollowUp(contact, id, note));
        return ledger.find(contact);
    }

    @Override
    public Row close(Row opportunity, Opportunity.Stage stage) {
        return ledger.move(opportunity, stage.label());
    }

    @Override
    public Row convert(long opportunityId, String actor) {
        long order = ledger.open(new Ledger.Header("order", "待排产", opportunityId, actor), "");
        // 经办人可以代办，但合同必须复制已锁定商机的客户和报价。
        if (opportunities.convert(order, opportunityId) != 1) throw new IllegalStateException(
            "商机报价缺失，无法生成销售订单"
        );
        return ledger.find(order);
    }
}
