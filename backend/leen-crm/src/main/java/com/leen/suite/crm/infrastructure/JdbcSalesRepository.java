package com.leen.suite.crm.infrastructure;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.crm.domain.Opportunity;
import com.leen.suite.crm.repository.SalesRepository;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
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
        long id = ledger.open(new Ledger.Header("lead", Opportunity.Stage.OPEN.label(), null, actor), "");
        db.update(sql("crm/insert-opportunity"), id, customerId, quote.product(), quote.units(), quote.amount());
        return ledger.find(id);
    }

    /** 客户首次建档时还没有可锁的行。并发首次录入在定义锁后重查，已有客户无需争用该锁。 */
    private long customer(String actor, String name) {
        String sql = sql("crm/find-customer-id");
        var existing = db.queryForList(sql, Long.class, actor, name);
        if (!existing.isEmpty()) return existing.getFirst();
        ledger.serialize("crm_customer");
        db.update(sql("crm/ensure-customer"), actor, name, actor, name);
        return db.queryForObject(sql, Long.class, actor, name);
    }

    @Override
    public Row lockOpen(Long id) {
        return ledger.lock(id, "lead", Opportunity.Stage.OPEN.label());
    }

    @Override
    public Row follow(long id, String note, String actor) {
        long contact = ledger.open(new Ledger.Header("contact", "已跟进", id, actor), "");
        db.update(sql("crm/insert-follow-up"), contact, id, note);
        return ledger.find(contact);
    }

    @Override
    public Row close(Row opportunity, Opportunity.Stage stage) {
        return ledger.move(opportunity, stage.label());
    }

    @Override
    public Row convert(long opportunityId, String actor) {
        long order = ledger.open(new Ledger.Header("order", "待排产", opportunityId, actor), "");
        // 即使由管理员代办，客户归属和报价仍从已锁定的商机获取，而非当前账号和请求参数。
        int inserted = db.update(sql("crm/convert-order"), order, opportunityId);
        if (inserted != 1) throw new IllegalStateException("商机报价缺失，无法生成销售订单");
        return ledger.find(order);
    }
}
