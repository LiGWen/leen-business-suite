package com.ligwen.suite.identity;

import com.ligwen.suite.kernel.AccessPolicy;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** 内置岗位沿用部署变量，个人账号来自数据库。每次构造新的身份对象，避免会话清除共享密码摘要。 */
@Service
class AccountLookup implements UserDetailsService {

    private final JdbcTemplate db;
    private final Map<String, String> builtIns = new HashMap<>();

    AccountLookup(JdbcTemplate db, Environment environment, PasswordEncoder encoder) {
        this.db = db;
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
        return db
            .query(
                """
                select a.username,a.password_hash,a.role_key,d.name,a.enabled,a.revision
                  from staff_account a join department d on d.id=a.department_id
                 where a.username=?""",
                (rs, i) ->
                    new StaffIdentity(
                        rs.getString("username"),
                        rs.getString("password_hash"),
                        rs.getString("role_key"),
                        rs.getString("name"),
                        rs.getBoolean("enabled"),
                        rs.getLong("revision")
                    ),
                username
            )
            .stream()
            .findFirst()
            .orElseThrow(() -> new UsernameNotFoundException("账号或密码错误"));
    }

    /** 即使停用后又重新启用，旧会话的版本仍然不匹配。 */
    boolean isCurrent(StaffIdentity staff) {
        return (
            staff.revision() == 0 ||
            Boolean.TRUE.equals(
                db.queryForObject(
                    """
                    select exists(select 1 from staff_account where username=? and enabled=true and revision=?)
                    """,
                    Boolean.class,
                    staff.getUsername(),
                    staff.revision()
                )
            )
        );
    }
}
