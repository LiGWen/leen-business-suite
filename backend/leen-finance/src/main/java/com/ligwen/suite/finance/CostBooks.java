package com.ligwen.suite.finance;

import static java.math.BigDecimal.ZERO;

import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** 一次财务查询的计算过程：索引原单、顺序回放业务事件、汇总到订单。 */
final class CostBooks {

    private final Map<Long, Row> documents = new LinkedHashMap<>();
    private final Map<Long, List<Row>> allocationsByWork = new HashMap<>();
    private final Set<Long> materialPurchases = new HashSet<>();
    private final Map<String, Stock> inventory = new HashMap<>();
    private final Map<Long, BigDecimal> materialByOrder = new HashMap<>();
    private final Map<Long, BigDecimal> processingByOrder = new HashMap<>();
    private final Map<Long, BigDecimal> collectedByOrder = new HashMap<>();
    private final List<Finance.Entry> postings = new ArrayList<>();

    CostBooks(List<Row> rows) {
        for (Row row : rows) {
            documents.put(row.id(), row);
            if (row.kind().equals("raw")) materialPurchases.add(row.parentId());
            if (row.kind().equals("allocation")) {
                allocationsByWork.computeIfAbsent(row.parentId(), id -> new ArrayList<>()).add(row);
            }
        }
    }

    /** 收发动作在物料锁内写审计。必须按完整事件顺序计价，不能按工单号或最近 100 条日志推算。 */
    void replay(JdbcTemplate db) {
        db.query(
            """
            select action, record_id from event_log
             where action in ('arrive','receiveRaw','issue','processing','closeOrder','collect','pay')
             order by id
            """,
            result -> {
                Row source = documents.get(result.getLong("record_id"));
                post(result.getString("action"), source);
            }
        );
    }

    private void post(String action, Row source) {
        switch (action) {
            case "arrive" -> {
                // 普通采购没有仓储收料步骤；只有绑定物料的采购才先进入在途物资。
                String debit = materialPurchases.contains(source.id()) ? "在途物资" : "其他采购";
                recordEntry(source, "采购到货", debit, "应付账款", source.amount());
            }
            case "receiveRaw" -> receive(source);
            case "issue" -> issue(source);
            case "processing" -> {
                Row work = documents.get(source.parentId());
                processingByOrder.merge(work.parentId(), source.amount(), BigDecimal::add);
                recordEntry(source, "工单加工费", "生产成本", "应计加工费", source.amount());
            }
            case "closeOrder" -> {
                recordEntry(source, "结单确认收入", "应收账款", "主营业务收入", source.amount());
                recordEntry(source, "结转已录成本", "主营业务成本", "生产成本", totalCost(source.id()));
            }
            case "collect" -> {
                collectedByOrder.merge(source.parentId(), source.amount(), BigDecimal::add);
                recordEntry(source, "销售回款", "银行存款", "应收账款", source.amount());
            }
            case "pay" -> recordEntry(source, "采购付款", "应付账款", "银行存款", source.amount());
            default -> throw new IllegalStateException("未定义的财务事件：" + action);
        }
    }

    private void recordEntry(Row source, String memo, String debit, String credit, BigDecimal amount) {
        if (amount.signum() > 0) postings.add(new Finance.Entry(source.id(), memo, debit, credit, amount));
    }

    private void receive(Row raw) {
        BigDecimal cost = documents.get(raw.parentId()).amount();
        inventory.computeIfAbsent(raw.title(), code -> new Stock()).receive(raw.qty(), cost);
        recordEntry(raw, "收料 · " + raw.title(), "原材料", "在途物资", cost);
    }

    private void issue(Row work) {
        for (Row line : allocationsByWork.get(work.id())) {
            Stock stock = inventory.get(line.title());
            if (stock == null) throw new IllegalStateException("缺少原料收料历史：" + line.title());
            BigDecimal cost = stock.take(line.qty());
            materialByOrder.merge(work.parentId(), cost, BigDecimal::add);
            recordEntry(line, "领料 · " + line.title(), "生产成本", "原材料", cost);
        }
    }

    private BigDecimal totalCost(long orderId) {
        return materialByOrder.getOrDefault(orderId, ZERO).add(processingByOrder.getOrDefault(orderId, ZERO));
    }

    private Finance.OrderCost orderCost(Row order) {
        long id = order.id();
        BigDecimal total = totalCost(id);
        // 未结单或未登记成本时显示“待核算”，避免把合同额误报为毛利。
        BigDecimal gross =
            order.status().equals("已结单") && total.signum() > 0 ? order.amount().subtract(total) : null;
        return new Finance.OrderCost(
            id,
            order.amount(),
            materialByOrder.getOrDefault(id, ZERO),
            processingByOrder.getOrDefault(id, ZERO),
            total,
            gross,
            collectedByOrder.getOrDefault(id, ZERO)
        );
    }

    Finance snapshot() {
        var orders = documents
            .values()
            .stream()
            .filter(row -> row.kind().equals("order"))
            .map(this::orderCost)
            .toList();
        return Finance.summarize(orders, postings);
    }

    /** 每个物料编码单独计价。最后一次领完时取走全部余额，避免逐次四舍五入留下尾差。 */
    private static final class Stock {

        private long units;
        private BigDecimal value = ZERO;

        void receive(int quantity, BigDecimal cost) {
            units += quantity;
            value = value.add(cost);
        }

        BigDecimal take(int quantity) {
            if (quantity > units) throw new IllegalStateException("原料收发历史不完整");
            BigDecimal cost =
                quantity == units
                    ? value
                    : value
                          .multiply(BigDecimal.valueOf(quantity))
                          .divide(BigDecimal.valueOf(units), 2, RoundingMode.HALF_UP);
            units -= quantity;
            value = value.subtract(cost);
            return cost;
        }
    }
}
