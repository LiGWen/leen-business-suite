package com.leen.suite.identity;

import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Repository;

/** 身份事件与业务单据日志分开保存，不接收密码、密码摘要、会话标识或请求正文。 */
@Repository
class IdentityAudit {

    record Event(String username, String event, OffsetDateTime at) {}

    private final IdentityEventMapper events;

    IdentityAudit(IdentityEventMapper events) {
        this.events = events;
    }

    void record(String username, String event) {
        events.insert(new IdentityEventMapper.IdentityEvent(username, event));
    }

    List<Event> latest() {
        return events.latest();
    }
}
