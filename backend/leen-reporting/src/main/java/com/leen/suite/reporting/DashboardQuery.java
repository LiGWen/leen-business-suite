package com.leen.suite.reporting;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.finance.Finance;
import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.kernel.Row;
import com.leen.suite.manufacturing.MaterialRequirements;
import com.leen.suite.manufacturing.repository.StockLedger;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 先限定可见记录，再计算指标。物料、审计和财务必须来自同一份数据库快照。 */
@Service
public class DashboardQuery {

    private final JdbcTemplate db;

    public DashboardQuery(JdbcTemplate db) {
        this.db = db;
    }

    private static final RowMapper<Row> MAPPER = DataClassRowMapper.newInstance(Row.class);

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Dashboard read(String actor) {
        String role = AccessPolicy.roleOf(actor);
        boolean supervisor = AccessPolicy.isSupervisor(role);
        // 个人可看自己的申请与工单。调岗后，采购、人事、客户跟进等敏感记录还必须满足当前岗位。
        var rows = db
            .query(sql("reporting/visible-documents"), MAPPER, supervisor, actor, role, role, role, role, actor)
            .stream()
            .map(r -> r.mask(role))
            .toList();
        List<Event> events = db.query(
            sql("reporting/visible-events"),
            (rs, i) ->
                new Event(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getObject(4, OffsetDateTime.class)),
            actor,
            supervisor
        );
        var materials = MaterialRequirements.balances(db, rows);
        Finance finance = supervisor ? Finance.read(db, rows) : null;
        return new Dashboard(
            rows,
            DashboardMetrics.calculate(rows, materials, StockLedger.finishedOnHand(db)),
            events,
            materials,
            finance
        );
    }
}
