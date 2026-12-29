package com.leen.suite.manufacturing.repository;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 手工排产、自动排程、补产和返工使用同一入口；原工单和补产工单都指向同一销售订单。 */
@Repository
public class WorkOrders {

    private final Ledger ledger;
    private final JdbcTemplate db;

    public WorkOrders(Ledger ledger, JdbcTemplate db) {
        this.ledger = ledger;
        this.db = db;
    }

    public Row create(String product, String remark, int units, long orderId, String actor) {
        long id = ledger.open(new Ledger.Header("work", "待开工", orderId, actor), remark);
        db.update(sql("manufacturing/insert-work-order"), id, orderId, product, units);
        return ledger.find(id);
    }
}
