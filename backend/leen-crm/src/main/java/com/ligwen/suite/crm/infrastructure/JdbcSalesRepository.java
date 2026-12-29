package com.ligwen.suite.crm.infrastructure;

import com.ligwen.suite.crm.domain.Opportunity;
import com.ligwen.suite.crm.repository.SalesRepository;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSalesRepository implements SalesRepository {

    private final Ledger ledger;
    private final JdbcTemplate db;

    JdbcSalesRepository(Ledger ledger, JdbcTemplate db) {
        this.ledger = ledger;
        this.db = db;
    }

    @Override
    public Row create(Opportunity quote, String actor) {
        long customerId = customer(actor, quote.customer());
        long id = ledger.open("lead", Opportunity.Stage.OPEN.label(), null, actor, "");
        db.update(
            """
            insert into crm_opportunity(document_id,customer_id,product_name,units,quoted_amount)
            values(?,?,?,?,?)""",
            id,
            customerId,
            quote.product(),
            quote.units(),
            quote.amount()
        );
        return ledger.find(id);
    }

    /** 客户首次建档时还没有可锁的行。并发首次录入在定义锁后重查，已有客户无需争用该锁。 */
    private long customer(String actor, String name) {
        String sql = "select id from crm_customer where account_owner=? and customer_name=?";
        var existing = db.queryForList(sql, Long.class, actor, name);
        if (!existing.isEmpty()) return existing.getFirst();
        ledger.serialize("crm_customer");
        db.update(
            """
            insert into crm_customer(account_owner,customer_name)
            select ?,? where not exists (select 1 from crm_customer where account_owner=? and customer_name=?)""",
            actor,
            name,
            actor,
            name
        );
        return db.queryForObject(sql, Long.class, actor, name);
    }

    @Override
    public Row lockOpen(Long id) {
        return ledger.lock(id, "lead", Opportunity.Stage.OPEN.label());
    }

    @Override
    public Row follow(long id, String note, String actor) {
        long contact = ledger.open("contact", "已跟进", id, actor, "");
        db.update("insert into crm_follow_up(document_id,opportunity_id,content) values(?,?,?)", contact, id, note);
        return ledger.find(contact);
    }

    @Override
    public Row close(Row opportunity, Opportunity.Stage stage) {
        return ledger.move(opportunity, stage.label());
    }

    @Override
    public Row convert(long opportunityId, String actor) {
        long order = ledger.open("order", "待排产", opportunityId, actor, "");
        // 即使由管理员代办，客户归属和报价仍从已锁定的商机获取，而非当前账号和请求参数。
        int inserted = db.update(
            """
            insert into sales_order(document_id,opportunity_id,customer_id,contract_name,product_name,units,contract_amount)
            select ?, p.document_id, p.customer_id, c.customer_name, p.product_name, p.units, p.quoted_amount
            from crm_opportunity p join crm_customer c on c.id=p.customer_id where p.document_id=?""",
            order,
            opportunityId
        );
        if (inserted != 1) throw new IllegalStateException("商机报价缺失，无法生成销售订单");
        return ledger.find(order);
    }
}
