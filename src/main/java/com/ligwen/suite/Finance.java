package com.ligwen.suite;

import static java.math.BigDecimal.ZERO;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** 管理核算快照。金额单位为元，按业务事件生成，并非可直接过账的法定凭证。 */
record Finance(
    BigDecimal receivable,
    BigDecimal payable,
    BigDecimal cashChange,
    BigDecimal rawValue,
    List<OrderCost> orders,
    List<Entry> entries,
    List<Account> accounts
) {
    record OrderCost(
        long id,
        BigDecimal contract,
        BigDecimal material,
        BigDecimal processing,
        BigDecimal total,
        BigDecimal gross,
        BigDecimal collected
    ) {}

    record Entry(long source, String memo, String debit, String credit, BigDecimal amount) {}

    record Account(String name, BigDecimal debit, BigDecimal credit) {
        BigDecimal net() {
            return debit.subtract(credit);
        }

        Account combine(Account other) {
            return new Account(name, debit.add(other.debit), credit.add(other.credit));
        }
    }

    static Row processing(Ledger ledger, Command command, String actor) {
        Row work = ledger.lock(command.id(), "work", "已完工");
        // 与销售结单争用同一订单锁，防止结转成本之后才写入加工费。
        ledger.lock(work.parentId(), "order", "已排产");
        if (!ledger.children(work.id(), "processing").isEmpty()) {
            throw Command.invalid("该工单已登记加工费");
        }
        return ledger.insert(
            "processing",
            work.title(),
            command.note(),
            0,
            command.money(),
            "已登记",
            work.id(),
            actor
        );
    }

    /** 每次读取都创建独立账簿，不能跨事务复用可变库存和累计金额。 */
    static Finance read(JdbcTemplate db, List<Row> rows) {
        var books = new CostBooks(rows);
        books.replay(db);
        return books.snapshot();
    }

    /** 借方发生额减贷方发生额为净借方余额；应付是负债，按相反方向展示。 */
    static Finance summarize(List<OrderCost> orders, List<Entry> postings) {
        Map<String, Account> accounts = new LinkedHashMap<>();
        for (Entry entry : postings) {
            accounts.merge(entry.debit(), new Account(entry.debit(), entry.amount(), ZERO), Account::combine);
            accounts.merge(entry.credit(), new Account(entry.credit(), ZERO, entry.amount()), Account::combine);
        }
        Account empty = new Account("", ZERO, ZERO);
        return new Finance(
            accounts.getOrDefault("应收账款", empty).net(),
            accounts.getOrDefault("应付账款", empty).net().negate(),
            accounts.getOrDefault("银行存款", empty).net(),
            accounts.getOrDefault("原材料", empty).net(),
            orders,
            List.copyOf(postings.reversed()),
            List.copyOf(accounts.values())
        );
    }
}
