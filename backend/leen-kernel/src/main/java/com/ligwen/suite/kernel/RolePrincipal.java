package com.ligwen.suite.kernel;

/** 授权只需要已认证的岗位，无需依赖个人账号表或密码实现。 */
public interface RolePrincipal {
    String role();
}
