package com.ligwen.suite.crm.repository;

import com.ligwen.suite.crm.domain.Opportunity;
import com.ligwen.suite.kernel.Row;

/** 仓储负责公共单号与领域表的对应关系，应用服务不依赖具体 SQL。 */
public interface SalesRepository {
    Row create(Opportunity quote, String actor);
    Row lockOpen(Long id);
    Row follow(long id, String note, String actor);
    Row close(Row opportunity, Opportunity.Stage stage);
    Row convert(long opportunityId, String actor);
}
