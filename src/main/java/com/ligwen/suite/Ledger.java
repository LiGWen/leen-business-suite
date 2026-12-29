package com.ligwen.suite;

import java.math.BigDecimal;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

/** 通用单据读写。调用方在 Workflow 事务中先锁定原单并验证状态，再执行下游写入。 */
@Repository
class Ledger {

    private final JdbcTemplate db;

    Ledger(JdbcTemplate db) {
        this.db = db;
    }

    private static final RowMapper<Row> MAPPER = DataClassRowMapper.newInstance(Row.class);

    Row lock(Long id, String kind, String status) {
        if (id == null) throw Command.invalid("请选择单据");
        var rows = db.query("select * from document where id=? for update", MAPPER, id);
        if (rows.isEmpty()) throw Command.invalid("找不到单据");
        Row r = rows.getFirst();
        if (
            (!kind.equals(r.kind()) && !kind.equals("approval")) || !status.equals(r.status())
        ) throw new ResponseStatusException(HttpStatus.CONFLICT, "单据类型或状态不符，请刷新后重试");
        return r;
    }

    Row insert(
        String kind,
        String title,
        String detail,
        int qty,
        BigDecimal amount,
        String state,
        Long parent,
        String actor
    ) {
        var key = new GeneratedKeyHolder();
        db.update(con -> {
            PreparedStatement stmt = con.prepareStatement(
                """
                insert into document(kind,title,detail,qty,amount,status,parent_id,owner)
                values(?,?,?,?,?,?,?,?)""",
                new String[] { "id" }
            );
            stmt.setString(1, kind);
            stmt.setString(2, title);
            stmt.setString(3, detail);
            stmt.setInt(4, qty);
            stmt.setBigDecimal(5, amount);
            stmt.setString(6, state);
            stmt.setObject(7, parent);
            stmt.setString(8, actor);
            return stmt;
        }, key);
        return find(Objects.requireNonNull(key.getKey()).longValue());
    }

    Row child(Row parent, String kind, int qty, String status, String actor) {
        return insert(kind, parent.title(), parent.detail(), qty, BigDecimal.ZERO, status, parent.id(), actor);
    }

    List<Row> children(long id, String kind) {
        return db.query("select * from document where parent_id=? and kind=? order by id", MAPPER, id, kind);
    }

    List<Row> lookup(String kind, String title, String status) {
        return db.query(
            "select * from document where kind=? and title=? and status=? order by id desc",
            MAPPER,
            kind,
            title,
            status
        );
    }

    void serialize(String scope) {
        db.queryForObject("select scope_name from definition_lock where scope_name=? for update", String.class, scope);
    }

    Row find(long id) {
        return db.queryForObject("select * from document where id=?", MAPPER, id);
    }

    Row move(Row r, String state) {
        db.update("update document set status=? where id=?", state, r.id());
        return find(r.id());
    }

    Row resolve(Row r, String state, String note) {
        String text = r.detail() + " · " + note;
        if (text.length() > 600) throw Command.invalid("原说明和处理意见合计过长");
        db.update("update document set status=?,detail=? where id=?", state, text, r.id());
        return find(r.id());
    }

    int remaining(Row parent, String kind) {
        return (
            parent.qty() -
            db.queryForObject(
                "select coalesce(sum(qty),0) from document where parent_id=? and kind=?",
                Integer.class,
                parent.id(),
                kind
            )
        );
    }

    void audit(String actor, Command cmd, Row result) {
        db.update(
            "insert into event_log(actor,action,record_id,note) values (?,?,?,?)",
            actor,
            cmd.action(),
            result.id(),
            cmd.detail()
        );
    }

    Dashboard read(String actor) {
        String role = AccessPolicy.roleOf(actor);
        boolean supervisor = AccessPolicy.isSupervisor(role);
        // 个人可看自己的申请与工单。调岗后，采购、人事、客户跟进等敏感记录还必须满足当前岗位。
        var rows = db
            .query(
                """
                select * from document where ? or (
                    kind not in ('employee','purchase','expense','lead','receipt','payment','ticket','transfer','contact','processing')
                    and (kind <> 'article' or status='已发布'))
                    or (owner=? and (kind in ('expense','ticket')
                        or (?='sales' and kind in ('lead','contact'))
                        or (?='office' and kind in ('employee','transfer','purchase','payment'))))
                    or (kind='ticket' and ?='sales')
                    or (?='office' and kind='payment' and parent_id in
                        (select id from document where kind='purchase' and owner=?))
                order by id desc""",
                MAPPER,
                supervisor,
                actor,
                role,
                role,
                role,
                role,
                actor
            )
            .stream()
            .map(r -> r.mask(role))
            .toList();
        List<Event> events = db.query(
            """
            select actor,action,record_id,happened_at from event_log where actor=? or ? order by id desc limit 100""",
            (rs, i) ->
                new Event(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getObject(4, OffsetDateTime.class)),
            actor,
            supervisor
        );
        var materials = Materials.balances(rows, new BillOfMaterials(db));
        Finance finance = supervisor ? Finance.read(db, rows) : null;
        return new Dashboard(rows, metrics(rows, materials), events, materials, finance);
    }

    /** 数量按可见记录累计；预留与在库分开，待入库批次不计入库存。 */
    private Map<String, Long> metrics(List<Row> rows, List<MaterialBalance> materials) {
        long onHand = rows
            .stream()
            .filter(r -> r.kind().equals("lot") && !r.status().equals("待入库"))
            .mapToLong(Row::qty)
            .sum();
        Map<String, Long> metrics = new LinkedHashMap<>(
            Map.of(
                "orders",
                rows
                    .stream()
                    .filter(r -> r.kind().equals("order"))
                    .count(),
                "ordered",
                sum(rows, "order"),
                "produced",
                sum(rows, "batch"),
                "passed",
                sum(rows, "lot"),
                "rejected",
                sum(rows, "reject"),
                "stock",
                onHand - sum(rows, "shipment"),
                "shipped",
                sum(rows, "shipment"),
                "openRepairs",
                count(rows, "repair", "待维修"),
                "pending",
                rows
                    .stream()
                    .filter(r -> Set.of("待审批", "待初审", "待复核").contains(r.status()))
                    .count()
            )
        );
        metrics.put("signed", sum(rows, "freight", "已签收"));
        metrics.put("inTransit", sum(rows, "freight", "运输中"));
        metrics.put("shortfall", metrics.get("ordered") - metrics.get("shipped"));
        metrics.put("closed", count(rows, "order", "已结单"));
        metrics.put("lines", count(rows, "line", "可排程"));
        metrics.put("awaitingPlan", count(rows, "order", "待排产"));
        metrics.put("products", count(rows, "product", "已发布"));
        metrics.put("devices", count(rows, "device", "监测中"));
        metrics.put("alarms", count(rows, "reading", "超限"));
        metrics.put("articles", count(rows, "article", "已发布"));
        metrics.put("tickets", count(rows, "ticket", "待解答"));
        metrics.put(
            "review",
            rows
                .stream()
                .filter(r -> r.status().equals("待复核"))
                .count()
        );
        metrics.put("receipts", count(rows, "receipt", "已登记"));
        metrics.put("payments", count(rows, "payment", "已登记"));
        metrics.put(
            "missingCodes",
            materials
                .stream()
                .filter(r -> r.shortage() > 0)
                .count()
        );
        metrics.put("awaitingIssue", count(rows, "work", "待领料"));
        metrics.put("awaitingRaw", count(rows, "raw", "待收料"));
        metrics.put("rework", sum(rows, "reject", "已转返工"));
        return metrics;
    }

    private static long count(List<Row> rows, String kind, String status) {
        return rows
            .stream()
            .filter(r -> kind.equals(r.kind()) && status.equals(r.status()))
            .count();
    }

    private static long sum(List<Row> rows, String kind, String status) {
        return rows
            .stream()
            .filter(r -> kind.equals(r.kind()) && status.equals(r.status()))
            .mapToLong(Row::qty)
            .sum();
    }

    private static long sum(List<Row> rows, String kind) {
        return rows
            .stream()
            .filter(r -> r.kind().equals(kind))
            .mapToLong(Row::qty)
            .sum();
    }
}
