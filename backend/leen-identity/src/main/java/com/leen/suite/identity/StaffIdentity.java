package com.leen.suite.identity;

import com.leen.suite.kernel.RolePrincipal;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/** Spring Security 成功认证后会清除密码，只把岗位和账号版本等身份信息留在会话中。 */
public final class StaffIdentity extends User implements RolePrincipal {

    private static final long serialVersionUID = 1L;
    private final String role;
    private final String department;
    private final long revision;
    // 只装载在本次请求的身份副本中；不把同部门人员清单写入 Redis 或共享会话。
    private transient com.leen.suite.kernel.ResourceAccess access;

    StaffIdentity scoped(com.leen.suite.kernel.ResourceAccess grants) {
        var copy = new StaffIdentity(getUsername(), "", role, department, isEnabled(), revision);
        copy.eraseCredentials();
        copy.access = grants;
        return copy;
    }

    @Override
    public com.leen.suite.kernel.ResourceAccess access() {
        return access;
    }

    StaffIdentity(String username, String hash, String role, String department, boolean enabled, long revision) {
        super(username, hash, enabled, true, true, true, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        this.role = role;
        this.department = department;
        this.revision = revision;
    }

    public String role() {
        return role;
    }

    String department() {
        return department;
    }

    long revision() {
        return revision;
    }
}
