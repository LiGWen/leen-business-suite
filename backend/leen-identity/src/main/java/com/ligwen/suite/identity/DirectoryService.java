package com.ligwen.suite.identity;

import com.ligwen.suite.kernel.AccessPolicy;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 一个账号绑定一个岗位和一个部门。部门用于归属展示，不等价于租户或数据隔离边界。 */
@Service
class DirectoryService {

    record Department(long id, String name) {}

    record Member(String username, String role, long departmentId, boolean enabled) {}

    record Directory(List<Department> departments, List<Member> users, List<IdentityAudit.Event> logins) {}

    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final IdentityAudit audit;

    DirectoryService(JdbcTemplate db, PasswordEncoder encoder, IdentityAudit audit) {
        this.db = db;
        this.encoder = encoder;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Directory read() {
        var departments = db.query("select id,name from department order by id", (rs, i) ->
            new Department(rs.getLong(1), rs.getString(2))
        );
        var users = db.query(
            "select username,role_key,department_id,enabled from staff_account order by username",
            (rs, i) -> new Member(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getBoolean(4))
        );
        return new Directory(departments, users, audit.latest());
    }

    @Transactional
    public void addDepartment(String name) {
        if (name == null || name.isBlank() || name.strip().length() > 80) throw invalid("部门名称须为 1–80 字");
        try {
            db.update("insert into department(name) values(?)", name.strip());
        } catch (DuplicateKeyException duplicate) {
            throw invalid("该部门已经存在");
        }
        audit.record("admin", "新增部门：" + name.strip());
    }

    @Transactional
    public void create(String username, String password, String role, Long departmentId) {
        if (
            username == null || !username.matches("[a-z][a-z0-9_.-]{2,31}") || AccessPolicy.ROLES.contains(username)
        ) throw invalid("账号须为 3–32 位且以小写字母开头，不能占用内置账号");
        if (!AccountLookup.validPassword(password)) throw invalid("密码至少 12 个字符，不超过 72 个 UTF-8 字节");
        validateAssignment(role, departmentId);
        try {
            db.update(
                "insert into staff_account(username,password_hash,role_key,department_id) values(?,?,?,?)",
                username,
                encoder.encode(password),
                role,
                departmentId
            );
        } catch (DuplicateKeyException duplicate) {
            throw invalid("账号已经存在");
        }
        audit.record("admin", "创建账号 " + username + " · " + role + " · 部门 #" + departmentId);
    }

    @Transactional
    public void update(String username, String role, Long departmentId, Boolean enabled) {
        validateAssignment(role, departmentId);
        if (enabled == null) throw invalid("请选择启用状态");
        // 更新与会话版本递增在同一条 SQL 内完成，保留用户名以便追溯历史经办人。
        int affected = db.update(
            """
            update staff_account set role_key=?, department_id=?, enabled=?, revision=revision+1 where username=?
            """,
            role,
            departmentId,
            enabled,
            username
        );
        if (affected == 0) throw invalid("找不到个人账号，内置账号不在此处管理");
        audit.record(
            "admin",
            "更新账号 " + username + " · " + role + " · 部门 #" + departmentId + (enabled ? " · 启用" : " · 停用")
        );
    }

    private void validateAssignment(String role, Long departmentId) {
        if (role == null || role.equals("admin") || !AccessPolicy.ROLES.contains(role)) throw invalid(
            "请选择非管理员岗位"
        );
        if (
            departmentId == null ||
            db.queryForObject("select count(*) from department where id=?", Integer.class, departmentId) == 0
        ) throw invalid("请选择已有部门");
    }

    private ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
