package com.leen.suite.app;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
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
        var rows = db.queryForList(sql("app/lock-document"), Long.class, id);
        if (rows.isEmpty()) throw Command.invalid("找不到单据");
        Row r = find(id);
        if (
            (!kind.equals(r.kind()) && !kind.equals("approval")) || !status.equals(r.status())
        ) throw new ResponseStatusException(HttpStatus.CONFLICT, "单据类型或状态不符，请刷新后重试");
        return r;
    }

    @Override
    public Row insert(Header header, Content content) {
        if (TYPED.contains(header.kind())) throw new IllegalArgumentException(
            "请通过领域仓储创建单据：" + header.kind()
        );
        return find(insertHeader(header, content));
    }

    private static final Set<String> TYPED = Set.of("lead", "contact", "order", "work");

    @Override
    public long open(Header header, String remark) {
        if (!TYPED.contains(header.kind())) throw new IllegalArgumentException("未注册的领域单据：" + header.kind());
        return insertHeader(header, Content.units("", remark, 0));
    }

    private long insertHeader(Header header, Content content) {
        var key = new GeneratedKeyHolder();
        db.update(con -> {
            PreparedStatement stmt = con.prepareStatement(sql("app/insert-document"), new String[] { "id" });
            stmt.setString(1, header.kind());
            stmt.setString(2, content.title());
            stmt.setString(3, content.detail());
            stmt.setInt(4, content.qty());
            stmt.setBigDecimal(5, content.amount());
            stmt.setString(6, header.status());
            stmt.setObject(7, header.parentId());
            stmt.setString(8, header.actor());
            return stmt;
        }, key);
        return Objects.requireNonNull(key.getKey()).longValue();
    }

    @Override
    public Row child(Row parent, String kind, int qty, String status, String actor) {
        return insert(
            new Header(kind, status, parent.id(), actor),
            Content.units(parent.title(), parent.detail(), qty)
        );
    }

    @Override
    public List<Row> children(long id, String kind) {
        return db.query(sql("app/find-children"), MAPPER, id, kind);
    }

    @Override
    public List<Row> lookup(String kind, String title, String status) {
        return db.query(sql("app/lookup-documents"), MAPPER, kind, title, status);
    }

    @Override
    public void serialize(String scope) {
        db.queryForObject(sql("app/lock-definition"), String.class, scope);
    }

    @Override
    public Row find(long id) {
        return db.queryForObject(sql("app/find-document"), MAPPER, id);
    }

    @Override
    public Row move(Row r, String state) {
        db.update(sql("app/update-status"), state, r.id());
        return find(r.id());
    }

    @Override
    public Row resolve(Row r, String state, String note) {
        String text = r.detail() + " · " + note;
        if (text.length() > 600) throw Command.invalid("原说明和处理意见合计过长");
        db.update(sql("app/resolve-document"), state, text, r.id());
        return find(r.id());
    }

    @Override
    public int remaining(Row parent, String kind) {
        return parent.qty() - db.queryForObject(sql("app/sum-child-units"), Integer.class, parent.id(), kind);
    }

    @Override
    public void audit(String actor, Command cmd, Row result) {
        db.update(sql("app/insert-business-event"), actor, cmd.action(), result.id(), cmd.detail());
    }
}
