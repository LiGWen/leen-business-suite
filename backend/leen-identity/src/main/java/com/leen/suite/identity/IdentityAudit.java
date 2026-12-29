package com.leen.suite.identity;

import static com.leen.suite.kernel.SqlFiles.sql;

import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 身份事件与业务单据日志分开保存，不接收密码、密码摘要、会话标识或请求正文。 */
@Repository
class IdentityAudit {

    record Event(String username, String event, OffsetDateTime at) {}

    private final JdbcTemplate db;

    IdentityAudit(JdbcTemplate db) {
        this.db = db;
    }

    void record(String username, String event) {
        db.update(sql("identity/insert-identity-event"), username, event);
    }

    List<Event> latest() {
        return db.query(sql("identity/recent-identity-events"), (rs, i) ->
            new Event(rs.getString(1), rs.getString(2), rs.getObject(3, OffsetDateTime.class))
        );
    }
}
