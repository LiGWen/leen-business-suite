package com.ligwen.suite.reporting;

import com.ligwen.suite.finance.Finance;

/** 在报表域生成本地展示明细，问答模块不依赖制造和财务实现。 */
public final class ManagementSummary {

    private ManagementSummary() {}

    public static String shortages(Dashboard dashboard) {
        return dashboard
            .materials()
            .stream()
            .filter(r -> r.shortage() > 0)
            .limit(10)
            .map(r -> r.code() + " 缺 " + r.shortage() + " 件")
            .collect(java.util.stream.Collectors.joining("；"));
    }

    public static String finance(Dashboard dashboard) {
        var finance = dashboard.finance();
        if (finance == null) return "仅经理和管理员可查财务汇总。";
        var costed = finance
            .orders()
            .stream()
            .filter(order -> order.gross() != null)
            .toList();
        var gross = costed
            .stream()
            .map(Finance.OrderCost::gross)
            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        return "累计应收 %.2f 元，采购应付 %.2f 元，收付净额 %.2f 元。%d 笔已结且有成本记录的订单，按已录成本估算毛利合计 %.2f 元。".formatted(
            finance.receivable(),
            finance.payable(),
            finance.cashChange(),
            costed.size(),
            gross
        );
    }
}
