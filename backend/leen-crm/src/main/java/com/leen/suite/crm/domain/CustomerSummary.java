package com.leen.suite.crm.domain;

import java.math.BigDecimal;

/** 客户维度的成交统计。合同额不等于已收款，跟进次数不参与金额汇总。 */
public record CustomerSummary(
    long id,
    String customer,
    String owner,
    long opportunities,
    long active,
    long followUps,
    long orders,
    BigDecimal contractAmount,
    String memo,
    long memoVersion
) {}
