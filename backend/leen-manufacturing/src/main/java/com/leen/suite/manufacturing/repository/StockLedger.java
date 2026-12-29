package com.leen.suite.manufacturing.repository;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.kernel.Row;
import com.leen.suite.manufacturing.domain.MovementType;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 实收实发只追加流水，来源单号唯一；依赖调用方锁定原料范围或成品批次。 */
@Repository
public class StockLedger {

    private final JdbcTemplate db;

    public StockLedger(JdbcTemplate db) {
        this.db = db;
    }

    public void post(Row source, MovementType type, String actor) {
        db.update(
            sql("manufacturing/insert-movement"),
            source.id(),
            type.name(),
            source.title(),
            type.signedUnits(source.kind(), source.qty()),
            actor
        );
    }

    /** 已领用量已经体现在负流水中，只需扣除仍在预留的数量。成品与原料即使同名也不能混算。 */
    public long availableRaw(String code) {
        return db.queryForObject(sql("manufacturing/available-raw"), Long.class, code);
    }

    /** 工作台仅展示组织共享的成品总量，流水明细另行授权。 */
    public static long finishedOnHand(JdbcTemplate db) {
        return db.queryForObject(sql("manufacturing/finished-on-hand"), Long.class);
    }

    public record Movement(long sourceId, MovementType type, String item, int delta, String actor, OffsetDateTime at) {}

    public List<Movement> recent(String keyword, int offset, int limit) {
        return db.query(
            sql("manufacturing/search-movements"),
            (rs, i) ->
                new Movement(
                    rs.getLong(1),
                    MovementType.valueOf(rs.getString(2)),
                    rs.getString(3),
                    rs.getInt(4),
                    rs.getString(5),
                    rs.getObject(6, OffsetDateTime.class)
                ),
            keyword,
            limit,
            offset
        );
    }
}
