package com.leen.suite.crm.application;

import com.leen.suite.crm.domain.CustomerSummary;
import com.leen.suite.crm.repository.CustomerDirectory;
import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.kernel.PageQuery;
import com.leen.suite.kernel.PageResult;
import org.springframework.stereotype.Service;

/** 销售查看本人客户，管理岗位查看全部。订单共享范围不等于客户档案的查询范围。 */
@Service
public record CustomerQuery(CustomerDirectory customers) {
    public PageResult<CustomerSummary> search(String actor, PageQuery query) {
        String role = AccessPolicy.requireLedger(actor, "customers");
        return PageResult.search(query, (term, offset, limit) ->
            customers.search(actor, AccessPolicy.isSupervisor(role), term, offset, limit)
        );
    }
}
