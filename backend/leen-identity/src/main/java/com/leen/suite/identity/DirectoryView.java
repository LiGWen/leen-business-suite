package com.leen.suite.identity;

import java.util.List;

/** 管理页只读投影，账号不包含认证摘要和内部会话版本。 */
record DirectoryView(List<Department> departments, List<Member> users, List<IdentityAudit.Event> logins) {
    record Department(long id, String name) {}

    record Member(String username, String role, long departmentId, boolean enabled) {}
}
