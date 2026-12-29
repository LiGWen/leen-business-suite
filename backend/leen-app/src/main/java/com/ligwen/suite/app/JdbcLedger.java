package com.ligwen.suite.app;

import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

/** 通用单据读写。调用方在 Workflow 事务中先锁定原单并验证状态，再执行下游写入。 */
@Repository
class JdbcLedger implements Ledger {

    private final JdbcTemplate db;

    JdbcLedger(JdbcTemplate db) {
        this.db = db;
    }

    private static final RowMapper<Row> MAPPER = DataClassRowMapper.newInstance(Row.class);

    @Override
    public Row lock(Long id, String kind, String status) {
        if (id == null) throw Command.invalid("请选择单据");
        // 只锁真实单据头；关联多个明细表的只读视图不支持跨数据库的 FOR UPDATE。
        var rows = db.queryForList("select id from document where id=? for update", Long.class, id);
        if (rows.isEmpty()) throw Command.invalid("找不到单据");
        Row r = find(id);
        if (
            (!kind.equals(r.kind()) && !kind.equals("approval")) || !status.equals(r.status())
        ) throw new ResponseStatusException(HttpStatus.CONFLICT, "单据类型或状态不符，请刷新后重试");
        return r;
    }

    @Override
    public Row insert(
        String kind,
        String title,
        String detail,
        int qty,
        BigDecimal amount,
        String state,
        Long parent,
        String actor
    ) {
        if (TYPED.contains(kind)) throw new IllegalArgumentException("请通过领域仓储创建单据：" + kind);
        return find(insertHeader(kind, title, detail, qty, amount, state, parent, actor));
    }

    private static final Set<String> TYPED = Set.of("lead", "contact", "order", "work");

    @Override
    public long open(String kind, String status, Long parent, String actor, String remark) {
        if (!TYPED.contains(kind)) throw new IllegalArgumentException("未注册的领域单据：" + kind);
        return insertHeader(kind, "", remark, 0, BigDecimal.ZERO, status, parent, actor);
    }

    private long insertHeader(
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
        return Objects.requireNonNull(key.getKey()).longValue();
    }

    @Override
    public Row child(Row parent, String kind, int qty, String status, String actor) {
        return insert(kind, parent.title(), parent.detail(), qty, BigDecimal.ZERO, status, parent.id(), actor);
    }

    @Override
    public List<Row> children(long id, String kind) {
        return db.query("select * from document_read where parent_id=? and kind=? order by id", MAPPER, id, kind);
    }

    @Override
    public List<Row> lookup(String kind, String title, String status) {
        return db.query(
            "select * from document_read where kind=? and title=? and status=? order by id desc",
            MAPPER,
            kind,
            title,
            status
        );
    }

    @Override
    public void serialize(String scope) {
        db.queryForObject("select scope_name from definition_lock where scope_name=? for update", String.class, scope);
    }

    @Override
    public Row find(long id) {
        return db.queryForObject("select * from document_read where id=?", MAPPER, id);
    }

    @Override
    public Row move(Row r, String state) {
        db.update("update document set status=? where id=?", state, r.id());
        return find(r.id());
    }

    @Override
    public Row resolve(Row r, String state, String note) {
        String text = r.detail() + " · " + note;
        if (text.length() > 600) throw Command.invalid("原说明和处理意见合计过长");
        db.update("update document set status=?,detail=? where id=?", state, text, r.id());
        return find(r.id());
    }

    @Override
    public int remaining(Row parent, String kind) {
        return (
            parent.qty() -
            db.queryForObject(
                "select coalesce(sum(qty),0) from document_read where parent_id=? and kind=?",
                Integer.class,
                parent.id(),
                kind
            )
        );
    }

    @Override
    public void audit(String actor, Command cmd, Row result) {
        db.update(
            "insert into event_log(actor,action,record_id,note) values (?,?,?,?)",
            actor,
            cmd.action(),
            result.id(),
            cmd.detail()
        );
    }
}
