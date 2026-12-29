package com.leen.suite.reporting;

import com.leen.suite.finance.FinanceQuery;
import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.manufacturing.MaterialRequirements;
import com.leen.suite.manufacturing.repository.StockLedger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 先限定可见记录，再计算指标。物料、审计和财务必须来自同一份数据库快照。 */
@Service
public class DashboardQuery {

    private final DashboardMapper dashboard;
    private final MaterialRequirements requirements;
    private final StockLedger stock;
    private final FinanceQuery finance;

    DashboardQuery(
        DashboardMapper dashboard,
        MaterialRequirements requirements,
        StockLedger stock,
        FinanceQuery finance
    ) {
        this.dashboard = dashboard;
        this.requirements = requirements;
        this.stock = stock;
        this.finance = finance;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Dashboard read(String actor) {
        String role = AccessPolicy.roleOf(actor);
        var visibility = new DashboardMapper.Visibility(actor, role, AccessPolicy.isSupervisor(role));
        var rows = dashboard
            .documents(visibility)
            .stream()
            .map(r -> r.mask(role))
            .toList();
        var materials = requirements.balances(rows);
        return new Dashboard(
            rows,
            DashboardMetrics.calculate(rows, materials, stock.finishedOnHand()),
            dashboard.events(visibility),
            materials,
            visibility.supervisor() ? finance.read(rows) : null
        );
    }
}
