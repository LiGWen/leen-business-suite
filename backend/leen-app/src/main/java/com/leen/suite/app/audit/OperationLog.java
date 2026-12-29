package com.leen.suite.app.audit;

import static com.leen.suite.kernel.SqlFiles.sql;

import com.leen.suite.kernel.LedgerPage;
import com.leen.suite.kernel.PageQuery;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 请求结束后才调用；与业务服务内的强一致事件账分开。 */
@Repository
class OperationLog {

    private final JdbcTemplate db;

    OperationLog(JdbcTemplate db) {
        this.db = db;
    }

    record Entry(String requestId, String actor, String operation, int status, long durationMs, OffsetDateTime at) {}

    record Write(String requestId, String actor, String operation, int status, long durationMs) {}

    void append(Write entry) {
        db.update(
            sql("app/insert-operation"),
            entry.requestId(),
            entry.actor(),
            entry.operation(),
            entry.status(),
            entry.durationMs()
        );
    }

    LedgerPage<Entry> search(PageQuery query) {
        return LedgerPage.search(query, (keyword, offset, limit) ->
            db.query(
                sql("app/search-operations"),
                (rs, i) ->
                    new Entry(
                        rs.getString("request_id"),
                        rs.getString("actor"),
                        rs.getString("operation_key"),
                        rs.getInt("http_status"),
                        rs.getLong("duration_ms"),
                        rs.getObject("happened_at", OffsetDateTime.class)
                    ),
                keyword,
                keyword,
                keyword,
                limit,
                offset
            )
        );
    }
}
