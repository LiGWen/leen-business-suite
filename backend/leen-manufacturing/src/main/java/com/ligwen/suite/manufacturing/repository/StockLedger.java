package com.ligwen.suite.manufacturing.repository;

import com.ligwen.suite.kernel.Row;
import com.ligwen.suite.manufacturing.domain.MovementType;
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
            """
            insert into inventory_movement(source_id,movement_type,item_name,units_delta,operator_name,moved_at)
            values(?,?,?,?,?,current_timestamp)""",
            source.id(),
            type.name(),
            source.title(),
            type.signedUnits(source.kind(), source.qty()),
            actor
        );
    }

    /** 已领用量已经体现在负流水中，只需扣除仍在预留的数量。成品与原料即使同名也不能混算。 */
    public long availableRaw(String code) {
        return db.queryForObject(
            "select coalesce(max(available),0) from raw_balance where item_name=?",
            Long.class,
            code
        );
    }

    /** 工作台仅展示组织共享的成品总量，流水明细另行授权。 */
    public static long finishedOnHand(JdbcTemplate db) {
        return db.queryForObject(
            "select coalesce(sum(units_delta),0) from inventory_movement where movement_type in ('FINISHED_IN','FINISHED_OUT')",
            Long.class
        );
    }

    public record Movement(long sourceId, MovementType type, String item, int delta, String actor, OffsetDateTime at) {}

    public List<Movement> recent(String keyword, int offset, int limit) {
        return db.query(
            """
            select source_id,movement_type,item_name,units_delta,operator_name,moved_at from inventory_movement
            where position(lower(?) in lower(item_name)) > 0
            order by moved_at desc nulls last, source_id desc limit ? offset ?""",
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
