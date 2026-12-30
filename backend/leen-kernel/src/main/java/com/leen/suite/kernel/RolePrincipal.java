package com.leen.suite.kernel;

/** 授权只需要已认证的岗位，无需依赖个人账号表或密码实现。 */
public interface RolePrincipal {
    String role();

    /** 内置岗位和未启用自定义角色的账号沿用旧策略。 */
    default ResourceAccess access() {
        return null;
    }
}
