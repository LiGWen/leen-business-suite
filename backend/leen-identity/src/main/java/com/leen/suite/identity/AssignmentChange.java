package com.leen.suite.identity;

/** 调岗业务对象合并路径账号和已校验的表单；不允许客户端设置会话版本。 */
record AssignmentChange(String username, String role, long departmentId, boolean enabled) {
    String auditMessage() {
        return "更新账号 " + username + " · " + role + " · 部门 #" + departmentId + (enabled ? " · 启用" : " · 停用");
    }
}
