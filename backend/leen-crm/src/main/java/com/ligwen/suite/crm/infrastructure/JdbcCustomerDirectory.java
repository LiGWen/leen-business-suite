package com.ligwen.suite.crm.infrastructure;

import com.ligwen.suite.crm.domain.CustomerSummary;
import com.ligwen.suite.crm.repository.CustomerDirectory;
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
            """
            select c.id,c.customer_name,c.account_owner,coalesce(p.total,0),coalesce(p.active,0),
                   coalesce(f.contacts,0),coalesce(s.orders,0),coalesce(s.amount,0)
            from crm_customer c
            left join (select customer_id,count(*) total,sum(case when d.status='跟进中' then 1 else 0 end) active
                       from crm_opportunity o join document d on d.id=o.document_id group by customer_id) p on p.customer_id=c.id
            left join (select o.customer_id,count(*) contacts from crm_follow_up u
                       join crm_opportunity o on o.document_id=u.opportunity_id group by o.customer_id) f on f.customer_id=c.id
            left join (select customer_id,count(*) orders,sum(contract_amount) amount
                       from sales_order group by customer_id) s on s.customer_id=c.id
            where (? or c.account_owner=?) and position(lower(?) in lower(c.customer_name)) > 0
            order by c.id desc limit ? offset ?""",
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
