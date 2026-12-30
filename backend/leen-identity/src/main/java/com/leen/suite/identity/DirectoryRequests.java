package com.leen.suite.identity;

import jakarta.validation.constraints.*;

/** 控制器入参，仅负责 HTTP 字段校验；用户名来自更新路径，操作者来自会话。 */
final class DirectoryRequests {

    private DirectoryRequests() {}

    record NewDepartment(
        @NotBlank(message = "请填写部门名称") @Size(max = 80, message = "部门名称不能超过 80 字") String name
    ) {}

    record RenameDepartment(
        @NotBlank(message = "请填写部门名称") @Size(max = 80, message = "部门名称不能超过 80 字") String name,
        @NotNull @Positive Long version
    ) {}

    record DepartmentVersion(@NotNull @Positive Long version) {}

    record NewUser(
        @NotBlank(message = "请填写账号")
        @Pattern(regexp = "[a-z][a-z0-9_.-]{2,31}", message = "账号须为 3–32 位且以小写字母开头")
        String username,
        @NotBlank(message = "请填写密码") String password,
        @NotBlank(message = "请选择岗位") String role,
        @NotNull(message = "请选择部门") @Positive(message = "部门编号必须为正数") Long departmentId
    ) {
        @Override
        public String toString() {
            return "NewUser[已隐藏]";
        }
    }

    record Assignment(
        @NotBlank(message = "请选择岗位") String role,
        @NotNull(message = "请选择部门") @Positive(message = "部门编号必须为正数") Long departmentId,
        @NotNull(message = "请选择启用状态") Boolean enabled
    ) {}
}
