package com.ligwen.suite.identity;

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
        db.update("insert into identity_event(username,event_type) values(?,?)", username, event);
    }

    List<Event> latest() {
        return db.query(
            """
            select username,event_type,happened_at from identity_event order by id desc limit 100
            """,
            (rs, i) -> new Event(rs.getString(1), rs.getString(2), rs.getObject(3, OffsetDateTime.class))
        );
    }
}
