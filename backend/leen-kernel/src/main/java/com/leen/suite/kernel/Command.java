package com.leen.suite.kernel;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** 业务写请求。只允许传目标单号和业务字段，经办人与岗位始终取自已验证会话。 */
public record Command(
    @jakarta.validation.constraints.NotBlank(message = "请选择业务动作") String action,
    Long id,
    @jakarta.validation.constraints.Size(max = 120, message = "名称不能超过 120 字") String title,
    @jakarta.validation.constraints.Size(max = 290, message = "说明请控制在 290 字以内") String detail,
    Integer qty,
    BigDecimal amount
) {
    public Command {
        action = action == null ? "" : action;
        title = title == null ? "" : title.strip();
        detail = detail == null ? "" : detail.strip();
    }

    public static ResponseStatusException invalid(String error) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, error);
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
