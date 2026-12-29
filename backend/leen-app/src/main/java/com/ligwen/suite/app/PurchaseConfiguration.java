package com.ligwen.suite.app;

import com.ligwen.suite.manufacturing.PurchaseRequest;
import com.ligwen.suite.operations.Approvals;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 在装配层连接两个业务域：物料采购和普通采购复用审批规则，仍在同一事务写入关联关系。 */
@Configuration(proxyBeanMethods = false)
class PurchaseConfiguration {

    @Bean
    PurchaseRequest purchaseRequest(Approvals approvals) {
        return approvals::submit;
    }
}
