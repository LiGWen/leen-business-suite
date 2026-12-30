package com.leen.suite.kernel;

import java.math.BigDecimal;

/** 工作流业务对象：统一规范化字段，各动作按业务语义读取数量、金额等；不携带会话身份。 */
public record Command(String action, Long id, String title, String detail, Integer qty, BigDecimal amount) {
    public Command {
        action = action == null ? "" : action;
        title = title == null ? "" : title.strip();
        detail = detail == null ? "" : detail.strip();
    }

    public static BusinessException invalid(String error) {
        return CommonError.INVALID_COMMAND.reject(error);
    }

    public String requiredTitle() {
        if (title.isBlank() || title.length() > 120) throw invalid("名称须为 1 至 120 字");
        return title;
    }

    public String note() {
        if (detail.isBlank()) throw invalid("请填写说明或处理意见");
        return detail;
    }

    public int units(int min, int max) {
        if (qty == null || qty < min || qty > max) throw invalid("数量须为 " + min + " 至 " + max + " 间的整数");
        return qty;
    }

    public BigDecimal money() {
        // 与数据库 NUMERIC(15,2) 一致，拒绝静默舍入业务输入。
        if (
            amount == null ||
            amount.signum() <= 0 ||
            amount.scale() > 2 ||
            amount.compareTo(new BigDecimal("10000000000000")) >= 0
        ) throw invalid("金额必须为正数，最多两位小数且小于十万亿元");
        return amount;
    }
}
