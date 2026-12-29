package com.leen.suite.identity;

import com.leen.suite.kernel.AccessPolicy;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** 内置岗位沿用部署变量，个人账号来自数据库。每次构造新的身份对象，避免会话清除共享密码摘要。 */
@Service
class AccountLookup implements UserDetailsService {

    private final DirectoryRepository directory;
    private final Map<String, String> builtIns = new HashMap<>();

    AccountLookup(DirectoryRepository directory, Environment environment, PasswordEncoder encoder) {
        this.directory = directory;
        String shared = environment.getProperty("LEEN_DEMO_PASSWORD");
        for (String role : AccessPolicy.ROLES) {
            String key = "LEEN_PASSWORD_" + role.toUpperCase(Locale.ROOT);
            String password = environment.getProperty(key, shared);
            if (!validPassword(password)) throw new IllegalStateException(
                "请配置 " + key + "，本机演示可使用 LEEN_DEMO_PASSWORD"
            );
            builtIns.put(role, encoder.encode(password));
        }
    }

    static boolean validPassword(String password) {
        return (
            password != null &&
            !password.isBlank() &&
            password.codePointCount(0, password.length()) >= 12 &&
            password.getBytes(StandardCharsets.UTF_8).length <= 72
        );
    }

    @Override
    public StaffIdentity loadUserByUsername(String username) {
        if (builtIns.containsKey(username)) return new StaffIdentity(
            username,
            builtIns.get(username),
            username,
            null,
            true,
            0
        );
        var identity = directory.identity(username);
        if (identity == null) throw new UsernameNotFoundException("账号或密码错误");
        return identity;
    }

    /** 即使停用后又重新启用，旧会话的版本仍然不匹配。 */
    boolean isCurrent(StaffIdentity staff) {
        return staff.revision() == 0 || directory.current(staff);
    }
}
