package com.leen.suite.identity;

import com.leen.suite.kernel.AccessPolicy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 一个账号绑定一个岗位和一个部门。部门用于归属展示，不等价于租户或数据隔离边界。 */
@Service
class DirectoryService {

    private final DirectoryRepository directory;
    private final PasswordEncoder encoder;
    private final IdentityAudit audit;

    DirectoryService(DirectoryRepository directory, PasswordEncoder encoder, IdentityAudit audit) {
        this.directory = directory;
        this.encoder = encoder;
        this.audit = audit;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DirectoryView read() {
        return new DirectoryView(
            directory.departments(),
            directory.archivedDepartments(),
            directory.members(),
            audit.latest()
        );
    }

    @Transactional
    public void addDepartment(DirectoryRequests.NewDepartment input) {
        String name = input.name().strip();
        try {
            directory.addDepartment(name);
        } catch (DuplicateKeyException duplicate) {
            throw invalid("该部门已经存在（含已归档部门）");
        }
        audit.management("新增部门：" + name);
    }

    @Transactional
    public void rename(long id, DirectoryRequests.RenameDepartment input) {
        String name = input.name().strip();
        try {
            if (!directory.rename(id, input.version(), name)) throw staleDepartment();
        } catch (DuplicateKeyException duplicate) {
            throw invalid("该部门已经存在（含已归档部门）");
        }
        audit.management("部门 #" + id + " 更名为：" + name);
    }

    @Transactional
    public void archive(long id, long version) {
        // 与新建账号、调入共用同一把部门行锁，防止检查为空后又有人调入。
        if (!directory.lockActive(id)) throw staleDepartment();
        if (directory.hasMembers(id)) throw invalid("请先转移部门下的全部账号（含停用账号）");
        if (!directory.changeArchiveState(id, version, true)) throw staleDepartment();
        audit.management("归档部门 #" + id);
    }

    @Transactional
    public void restore(long id, long version) {
        if (!directory.changeArchiveState(id, version, false)) throw staleDepartment();
        audit.management("恢复部门 #" + id);
    }

    private ResponseStatusException staleDepartment() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "部门版本或状态已变更，请刷新后重试");
    }

    @Transactional
    public void create(DirectoryRequests.NewUser input) {
        String username = input.username();
        if (AccessPolicy.ROLES.contains(username)) throw invalid("不能占用内置账号");
        if (!AccountLookup.validPassword(input.password())) throw invalid(
            "密码至少 12 个字符，不超过 72 个 UTF-8 字节"
        );
        String role = input.role();
        long departmentId = input.departmentId();
        validateAssignment(role, departmentId);
        try {
            directory.create(username, encoder.encode(input.password()), role, departmentId);
        } catch (DuplicateKeyException duplicate) {
            throw invalid("账号已经存在");
        }
        audit.management("创建账号 " + username + " · " + role + " · 部门 #" + departmentId);
    }

    @Transactional
    public void update(String username, DirectoryRequests.Assignment input) {
        validateAssignment(input.role(), input.departmentId());
        if (directory.assign(username, input) == 0) throw invalid("找不到个人账号，内置账号不在此处管理");
        audit.management(
            "更新账号 " +
                username +
                " · " +
                input.role() +
                " · 部门 #" +
                input.departmentId() +
                (input.enabled() ? " · 启用" : " · 停用")
        );
    }

    private void validateAssignment(String role, Long departmentId) {
        if (role == null || role.equals("admin") || !AccessPolicy.ROLES.contains(role)) throw invalid(
            "请选择非管理员岗位"
        );
        if (departmentId == null || !directory.lockActive(departmentId)) throw invalid("请选择已有部门");
    }

    private ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
