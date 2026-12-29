package com.leen.suite.identity;

import com.leen.suite.kernel.AccessPolicy;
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

    /** 管理事件取当前认证账号；登录失败等尚未认证的事件走显式账号入口。 */
    void management(String event) {
        record(AccessPolicy.currentActor(), event);
    }

    void record(String username, String event) {
        events.insert(new IdentityEventMapper.IdentityEvent(username, event));
    }

    List<Event> latest() {
        return events.latest();
    }
}
