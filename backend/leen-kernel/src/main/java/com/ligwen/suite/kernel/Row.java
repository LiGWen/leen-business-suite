package com.ligwen.suite.kernel;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Set;

/** 单据快照。owner 为实际账号，父单编号构成追溯链；脱敏只改变返回副本。 */
public record Row(
    long id,
    String kind,
    String title,
    String detail,
    int qty,
    BigDecimal amount,
    String status,
    Long parentId,
    String owner,
    OffsetDateTime createdAt
) {
    public Row mask(String role) {
        if (
            AccessPolicy.isSupervisor(role) || role.equals("sales") || !Set.of("lead", "order").contains(kind)
        ) return this;
        return new Row(id, kind, "客户 #" + id, detail, qty, BigDecimal.ZERO, status, parentId, owner, createdAt);
    }
}
