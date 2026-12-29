package com.leen.suite.kernel;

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

    /** 内部写入命令：单据归属与状态由服务端决定，不能直接绑定浏览器请求。 */
    record Header(String kind, String status, Long parentId, String actor) {}

    record Content(String title, String detail, int qty, BigDecimal amount) {
        public static Content units(String title, String detail, int qty) {
            return new Content(title, detail, qty, BigDecimal.ZERO);
        }

        public static Content money(String title, String detail, BigDecimal amount) {
            return new Content(title, detail, 0, amount);
        }
    }

    /** 先分配公共单号，再在同一事务中写领域明细。明细写完后才能通过 find 读取。 */
    long open(Header header, String remark);
    Row insert(Header header, Content content);
    Row child(Row parent, String kind, int qty, String status, String actor);
    Row move(Row row, String state);
    Row resolve(Row row, String state, String note);
    void audit(String actor, Command command, Row result);
}
