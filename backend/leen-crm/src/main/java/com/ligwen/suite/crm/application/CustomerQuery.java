package com.ligwen.suite.crm.application;

import com.ligwen.suite.crm.domain.CustomerSummary;
import com.ligwen.suite.crm.repository.CustomerDirectory;
import com.ligwen.suite.kernel.AccessPolicy;
import com.ligwen.suite.kernel.LedgerPage;
import org.springframework.stereotype.Service;

/** 销售查看本人客户，管理岗位查看全部。订单共享范围不等于客户档案的查询范围。 */
@Service
public record CustomerQuery(CustomerDirectory customers) {
    public LedgerPage<CustomerSummary> search(String actor, String keyword, int page) {
        String role = AccessPolicy.requireLedger(actor, "customers");
        return LedgerPage.search(keyword, page, (term, offset, limit) ->
            customers.search(actor, AccessPolicy.isSupervisor(role), term, offset, limit)
        );
    }
}
