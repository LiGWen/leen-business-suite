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
        var custom = AccessPolicy.custom(actor);
        if (custom != null) {
            var scopes = new java.util.HashMap<String, com.leen.suite.kernel.ResourceAccess.Owners>();
            for (String kind : custom.keys("kind:")) scopes.put(kind, custom.owners("kind:" + kind));
            var restricted = new DashboardMapper.Visibility(actor, role, false, scopes);
            var permitted = dashboard.documents(restricted).stream().map(custom::present).toList();
            // 全厂库存、成本和物料需求是跨单据全量口径，不能用受限快照伪造全厂余额。
            var visibleIds = permitted
                .stream()
                .filter(r -> custom.owners("menu:bip").permits(r.owner()))
                .map(r -> r.id())
                .collect(java.util.stream.Collectors.toSet());
            var events = visibleIds.isEmpty()
                ? java.util.List.<Event>of()
                : dashboard
                      .events(restricted)
                      .stream()
                      .filter(e -> visibleIds.contains(e.recordId()))
                      .toList();
            var metrics = DashboardMetrics.calculate(permitted, java.util.List.of(), 0);
            metrics.remove("stock");
            // 各环节的经办人可能不同，不能把两个不同范围的累计量相减当作真实欠交量。
            metrics.remove("shortfall");
            metrics.remove("missingCodes");
            var buttons = new java.util.HashMap<Long, java.util.Set<String>>();
            var actions = custom.keys("action:");
            for (var row : permitted) {
                var allowed = new java.util.TreeSet<String>();
                for (var action : actions)
                    if (custom.owners("action:" + action).permits(row.owner())) allowed.add(action);
                buttons.put(row.id(), allowed);
            }
            return new Dashboard(permitted, metrics, events, java.util.List.of(), null, buttons);
        }
        var visibility = new DashboardMapper.Visibility(actor, role, AccessPolicy.isSupervisor(role), null);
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
            visibility.supervisor() ? finance.read(rows) : null,
            null
        );
    }
}
