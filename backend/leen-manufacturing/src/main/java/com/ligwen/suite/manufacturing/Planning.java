package com.ligwen.suite.manufacturing;

import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import com.ligwen.suite.manufacturing.repository.WorkOrders;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 产品发布与产能排程。排产先锁订单，再锁产品定义和产线，最后由 Materials 预留库存。 */
@Component
class Planning implements ActionModule {

    @Override
    public void register(Registration actions) {
        actions.bind("product", this::product);
        actions.bind("publish", (c, actor) -> publish(c));
        actions.bind("plan", this::schedule);
        actions.bind("schedule", this::schedule);
    }

    private final Materials materials;

    private final WorkOrders workOrders;
    private final Ledger ledger;
    private final JdbcTemplate db;

    Planning(Ledger ledger, JdbcTemplate db, WorkOrders workOrders, Materials materials) {
        this.materials = materials;
        this.ledger = ledger;
        this.db = db;
        this.workOrders = workOrders;
    }

    Row product(Command c, String actor) {
        ledger.serialize("product");
        String name = c.requiredTitle();
        int revision =
            db.queryForObject("select count(*) from document where kind='product' and title=?", Integer.class, name) +
            1;
        return ledger.insert(
            "product",
            name,
            "V" + revision + " · " + c.note(),
            revision,
            BigDecimal.ZERO,
            "草稿",
            null,
            actor
        );
    }

    Row publish(Command c) {
        ledger.serialize("product");
        Row draft = ledger.lock(c.id(), "product", "草稿");
        for (Row old : ledger.lookup("product", draft.title(), "已发布")) {
            if (old.qty() >= draft.qty()) throw Command.invalid("已有更新版本发布，请创建新版本");
            ledger.move(old, "已归档");
        }
        for (String kind : java.util.List.of("component", "assembly"))
            for (Row part : ledger.children(draft.id(), kind)) ledger.move(part, "已启用");
        return ledger.move(draft, "已发布");
    }

    /** 产线按自然日独占。优先选最早完工的方案，日期相同时按产线编号固定选择顺序。 */
    record Slot(long line, String name, LocalDate start, LocalDate end) {}

    Row schedule(Command c, String actor) {
        Row order = ledger.lock(c.id(), "order", "待排产");
        ledger.serialize("product");
        var products = ledger.lookup("product", order.detail(), "已发布");
        if (c.action().equals("plan")) {
            ledger.move(order, "已排产");
            Row work = workOrders.create(
                order.detail().substring(0, Math.min(120, order.detail().length())),
                "订单 #" + order.id(),
                order.qty(),

                order.id(),
                actor
            );
            return materials.reserve(work, products.isEmpty() ? null : products.getFirst().id(), null, false, actor);
        }
        ledger.serialize("line");
        if (products.isEmpty()) throw Command.invalid("请在产品版本中发布与订单产品同名的版本");
        Row product = products.getFirst();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        Slot chosen = db
            .query(
                """
                select d.id,d.title,d.qty,max(r.end_day) as last_day from document d
                left join reservation r on r.line_id=d.id where d.kind='line'
                group by d.id,d.title,d.qty order by d.id""",
                (rs, i) -> {
                    LocalDate last = rs.getObject("last_day", LocalDate.class);
                    LocalDate start = last == null || last.isBefore(today) ? today : last.plusDays(1);
                    long days = Math.ceilDiv(order.qty(), rs.getInt("qty"));
                    return new Slot(rs.getLong("id"), rs.getString("title"), start, start.plusDays(days - 1));
                }
            )
            .stream()
            .min(java.util.Comparator.comparing(Slot::end).thenComparingLong(Slot::line))
            .orElseThrow(() -> Command.invalid("请先配置产线及日产能"));
        if (chosen.end().isAfter(today.plusYears(10))) throw Command.invalid("排程超过十年，请核对产能与数量");
        String note =
            "订单 #" +
            order.id() +
            " · " +
            chosen.name() +
            " · " +
            chosen.start() +
            " 至 " +
            chosen.end() +
            " · V" +
            product.qty() +
            "（产品 #" +
            product.id() +
            "）";
        ledger.move(order, "已排产");
        Row work = workOrders.create(
            product.title(),
            note,
            order.qty(),

            order.id(),
            actor
        );
        db.update(
            "insert into reservation(work_id,line_id,revision_id,start_day,end_day) values(?,?,?,?,?)",
            work.id(),
            chosen.line(),
            product.id(),
            chosen.start(),
            chosen.end()
        );
        return materials.reserve(work, product.id(), null, false, actor);
    }
}
