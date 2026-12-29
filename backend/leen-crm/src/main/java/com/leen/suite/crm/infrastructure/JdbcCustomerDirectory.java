package com.leen.suite.crm.infrastructure;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.crm.domain.CustomerSummary;
import com.leen.suite.crm.repository.CustomerDirectory;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCustomerDirectory implements CustomerDirectory {

    private final JdbcTemplate db;

    JdbcCustomerDirectory(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    public List<CustomerSummary> search(String actor, boolean supervisor, String keyword, int offset, int limit) {
        // 先按客户分别汇总跟进和订单，再连接客户。直接连接明细会将一份合同按跟进次数重复累计。
        return db.query(
            sql("crm/search-customers"),
            (rs, i) ->
                new CustomerSummary(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getLong(4),
                    rs.getLong(5),
                    rs.getLong(6),
                    rs.getLong(7),
                    rs.getBigDecimal(8)
                ),
            supervisor,
            actor,
            keyword,
            limit,
            offset
        );
    }
}
