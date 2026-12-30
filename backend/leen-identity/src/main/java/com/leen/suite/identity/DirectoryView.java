package com.leen.suite.identity;

import java.time.OffsetDateTime;
import java.util.List;

/** 管理页只读投影，账号不包含认证摘要和内部会话版本。 */
record DirectoryView(
    List<Department> departments,
    List<Department> archivedDepartments,
    List<Member> users,
    List<IdentityAudit.Event> logins
) {
    record Department(
        long id,
        String name,
        Long parentId,
        long version,
        String createdBy,
        OffsetDateTime createdAt,
        String updatedBy,
        OffsetDateTime updatedAt
    ) {}

    record Member(String username, String role, long departmentId, boolean enabled) {}
}
