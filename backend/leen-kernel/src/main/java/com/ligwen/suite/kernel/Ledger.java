package com.ligwen.suite.kernel;

import java.math.BigDecimal;
import java.util.List;

/** 业务单据的存取契约。实现由启动模块注入；涉及数量和状态变更时先锁父单，再计算余额。 */
public interface Ledger {
    Row lock(Long id, String kind, String status);
    void serialize(String scope);
    Row find(long id);
    List<Row> children(long id, String kind);
    List<Row> lookup(String kind, String title, String status);
    int remaining(Row parent, String kind);
    Row insert(
        String kind,
        String title,
        String detail,
        int qty,
        BigDecimal amount,
        String state,
        Long parent,
        String actor
    );
    Row child(Row parent, String kind, int qty, String status, String actor);
    Row move(Row row, String state);
    Row resolve(Row row, String state, String note);
    void audit(String actor, Command command, Row result);
}
