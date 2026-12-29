package com.ligwen.suite.crm.domain;

import java.math.BigDecimal;

/** 商机报价。成交时只复制原始报价，不采纳客户端再次提交的数量和金额。 */
public record Opportunity(String customer, String product, int units, BigDecimal amount) {
    public Opportunity {
        if (customer == null || customer.isBlank() || customer.length() > 120) throw new IllegalArgumentException(
            "客户名称须为 1 至 120 字"
        );
        if (product == null || product.isBlank() || product.length() > 120) throw new IllegalArgumentException(
            "产品名称须为 1 至 120 字"
        );
        if (units < 1 || units > 100000000) throw new IllegalArgumentException("数量须为 1 至 100000000 间的整数");
        if (
            amount == null ||
            amount.signum() <= 0 ||
            amount.scale() > 2 ||
            amount.compareTo(new BigDecimal("10000000000000")) >= 0
        ) throw new IllegalArgumentException("金额必须为正数，最多两位小数且小于十万亿元");
    }

    public enum Stage {
        OPEN("跟进中"),
        WON("已成交"),
        LOST("已流失");

        private final String label;

        Stage(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
