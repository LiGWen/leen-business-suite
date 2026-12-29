package com.ligwen.suite;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static java.math.BigDecimal.ZERO;

/** Read-only management books, reconstructed from committed source documents and the full audit trail. */
record Finance(BigDecimal receivable, BigDecimal payable, BigDecimal cashChange, BigDecimal rawValue,
               List<OrderCost> orders, List<Entry> entries, List<Account> accounts) {
    record OrderCost(long id, BigDecimal contract, BigDecimal material, BigDecimal processing,
                     BigDecimal total, BigDecimal gross, BigDecimal collected) {}
    record Entry(long source, String memo, String debit, String credit, BigDecimal amount) {}
    record Account(String name, BigDecimal debit, BigDecimal credit) {
        BigDecimal net() { return debit.subtract(credit); }
    }
    private static final String CASH="银行存款", AR="应收账款", AP="应付账款", RAW="原材料",
        TRANSIT="在途物资", WIP="生产成本";

    static Row processing(Ledger ledger,Command c,String actor) {
        Row work=ledger.lock(c.id(),"work","已完工");
        ledger.lock(work.parentId(),"order","已排产"); // Serialize with closing the order.
        if (!ledger.children(work.id(),"processing").isEmpty()) throw Command.invalid("该工单已登记加工费");
        return ledger.insert("processing",work.title(),c.note(),0,c.money(),"已登记",work.id(),actor);
    }

    private static class Stock {
        long units;
        BigDecimal value=ZERO;
        BigDecimal take(int qty) {
            if (qty>units) throw new IllegalStateException("原料收发历史不完整");
            BigDecimal cost=qty==units ? value : value.multiply(BigDecimal.valueOf(qty))
                .divide(BigDecimal.valueOf(units),2,RoundingMode.HALF_UP);
            units-=qty;
            value=value.subtract(cost);
            return cost;
        }
    }

    static Finance read(JdbcTemplate db,List<Row> rows) {
        Map<Long,Row> index=new HashMap<>();
        Map<Long,List<Row>> issues=new HashMap<>();
        Set<Long> rawPurchases=new HashSet<>();
        Map<Long,BigDecimal> processing=new HashMap<>(),materials=new HashMap<>(),received=new HashMap<>();
        List<Entry> postings=new ArrayList<>();
        for (Row r:rows) {
            index.put(r.id(),r);
            if (r.kind().equals("raw")) rawPurchases.add(r.parentId());
            if (r.kind().equals("allocation")) issues.computeIfAbsent(r.parentId(),k->new ArrayList<>()).add(r);
        }
        // Stock events are serialized by the materials lock. Use audit order, not purchase or work IDs.
        Map<String,Stock> inventory=new HashMap<>();
        db.query("""
            select action,record_id from event_log where action in
              ('arrive','receiveRaw','issue','processing','closeOrder','collect','pay') order by id""",rs->{
            Row r=index.get(rs.getLong(2));
            switch(rs.getString(1)) {
                case "arrive" -> postings.add(new Entry(r.id(),"采购到货",rawPurchases.contains(r.id())?TRANSIT:"其他采购",AP,r.amount()));
                case "receiveRaw" -> {
                    BigDecimal cost=index.get(r.parentId()).amount();
                    Stock stock=inventory.computeIfAbsent(r.title(),k->new Stock());
                    stock.units+=r.qty();
                    stock.value=stock.value.add(cost);
                    postings.add(new Entry(r.id(),"收料 · "+r.title(),RAW,TRANSIT,cost));
                }
                case "issue" -> {
                    for (Row line:issues.get(r.id())) {
                        BigDecimal cost=inventory.get(line.title()).take(line.qty());
                        materials.merge(r.parentId(),cost,BigDecimal::add);
                        if (cost.signum()>0) postings.add(new Entry(line.id(),"领料 · "+line.title(),WIP,RAW,cost));
                    }
                }
                case "processing" -> {
                    processing.merge(index.get(r.parentId()).parentId(),r.amount(),BigDecimal::add);
                    postings.add(new Entry(r.id(),"工单加工费",WIP,"应计加工费",r.amount()));
                }
                case "closeOrder" -> {
                    postings.add(new Entry(r.id(),"结单确认收入",AR,"主营业务收入",r.amount()));
                    BigDecimal cost=materials.getOrDefault(r.id(),ZERO).add(processing.getOrDefault(r.id(),ZERO));
                    if (cost.signum()>0) postings.add(new Entry(r.id(),"结转已录成本","主营业务成本",WIP,cost));
                }
                case "collect" -> {
                    received.merge(r.parentId(),r.amount(),BigDecimal::add);
                    postings.add(new Entry(r.id(),"销售回款",CASH,AR,r.amount()));
                }
                case "pay" -> postings.add(new Entry(r.id(),"采购付款",AP,CASH,r.amount()));
            }
        });
        List<OrderCost> orders=new ArrayList<>();
        for (Row r:rows) if (r.kind().equals("order")) {
            BigDecimal material=materials.getOrDefault(r.id(),ZERO), fee=processing.getOrDefault(r.id(),ZERO);
            BigDecimal cost=material.add(fee);
            BigDecimal gross=r.status().equals("已结单") && cost.signum()>0 ? r.amount().subtract(cost) : null;
            orders.add(new OrderCost(r.id(),r.amount(),material,fee,cost,gross,received.getOrDefault(r.id(),ZERO)));
        }
        Map<String,Account> accounts=new LinkedHashMap<>();
        for (Entry e:postings) {
            accounts.merge(e.debit(),new Account(e.debit(),e.amount(),ZERO),Finance::combine);
            accounts.merge(e.credit(),new Account(e.credit(),ZERO,e.amount()),Finance::combine);
        }
        Account empty=new Account("",ZERO,ZERO);
        return new Finance(accounts.getOrDefault(AR,empty).net(),accounts.getOrDefault(AP,empty).net().negate(),
            accounts.getOrDefault(CASH,empty).net(),accounts.getOrDefault(RAW,empty).net(),orders,
            postings.reversed(),List.copyOf(accounts.values()));
    }

    private static Account combine(Account a, Account b) {
        return new Account(a.name(),a.debit().add(b.debit()),a.credit().add(b.credit()));
    }
}
