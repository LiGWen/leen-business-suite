package com.leen.suite.identity;

import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.kernel.BusinessException;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 一个账号绑定一个基础岗位和一个部门。部门是可选数据范围的计算依据，不等价于租户。 */
@Service
class DirectoryService {

    private final DirectoryRepository directory;
    private final PasswordEncoder encoder;
    private final IdentityAudit audit;
    private final com.leen.suite.kernel.Ledger ledger;
    private final DepartmentMapper departments;

    DirectoryService(
        DirectoryRepository directory,
        PasswordEncoder encoder,
        IdentityAudit audit,
        com.leen.suite.kernel.Ledger ledger,
        DepartmentMapper departments
    ) {
        this.ledger = ledger;
        this.departments = departments;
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
    public void addDepartment(String departmentName) {
        String name = departmentName.strip();
        try {
            directory.addDepartment(name);
        } catch (DuplicateKeyException duplicate) {
            throw IdentityError.IAM_DEPARTMENT_EXISTS.reject("该部门已经存在（含已归档部门）");
        }
        audit.management("新增部门：" + name);
    }

    @Transactional
    public void rename(DirectoryCommands.Rename input) {
        try {
            if (!directory.rename(input.id(), input.version(), input.name())) throw staleDepartment();
        } catch (DuplicateKeyException duplicate) {
            throw IdentityError.IAM_DEPARTMENT_EXISTS.reject("该部门已经存在（含已归档部门）");
        }
        audit.management("部门 #" + input.id() + " 更名为：" + input.name());
    }

    @Transactional
    public void move(long id, long version, Long parentId) {
        // 树形变更必须互斥，避免两个管理员分别把 A、B 同时移到对方下面。
        ledger.serialize("directory_tree");
        var current = departments.selectById(id);
        if (current == null) throw staleDepartment();
        var seen = new java.util.HashSet<Long>();
        seen.add(id);
        for (Long cursor = parentId; cursor != null; ) {
            if (!seen.add(cursor)) throw invalid("上级不能是当前部门或其下级");
            var parent = departments.selectById(cursor);
            if (parent == null) throw invalid("上级部门不存在或已归档");
            cursor = parent.getParentId();
        }
        var update = com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaUpdate(DepartmentEntity.class)
            .eq(DepartmentEntity::getId, id)
            .eq(DepartmentEntity::getVersion, version)
            .set(DepartmentEntity::getParentId, parentId)
            .setIncrBy(DepartmentEntity::getVersion, 1);
        if (departments.update(new DepartmentEntity(), update) != 1) throw staleDepartment();
        audit.change(
            "部门:" + id,
            "上级:" + Objects.toString(current.getParentId(), "根节点"),
            "上级:" + Objects.toString(parentId, "根节点")
        );
        audit.management("部门 #" + id + " 调整上级为 " + (parentId == null ? "根节点" : "#" + parentId));
    }

    @Transactional
    public void archive(long id, long version) {
        ledger.serialize("directory_tree");
        if (
            departments.exists(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaQuery(DepartmentEntity.class).eq(
                    DepartmentEntity::getParentId,
                    id
                )
            )
        ) throw IdentityError.IAM_DEPARTMENT_IN_USE.reject("请先调整下级部门");
        // 与新建账号、调入共用同一把部门行锁，防止检查为空后又有人调入。
        if (!directory.lockActive(id)) throw staleDepartment();
        if (directory.hasMembers(id)) throw IdentityError.IAM_DEPARTMENT_IN_USE.reject(
            "请先转移部门下的全部账号（含停用账号）"
        );
        if (!directory.changeArchiveState(id, version, true)) throw staleDepartment();
        audit.management("归档部门 #" + id);
    }

    @Transactional
    public void restore(long id, long version) {
        ledger.serialize("directory_tree");
        for (var archived : directory.archivedDepartments()) {
            if (
                archived.id() == id &&
                archived.parentId() != null &&
                departments.selectById(archived.parentId()) == null
            ) throw invalid("请先恢复上级部门");
        }
        if (!directory.changeArchiveState(id, version, false)) throw staleDepartment();
        audit.management("恢复部门 #" + id);
    }

    private BusinessException staleDepartment() {
        return IdentityError.IAM_DEPARTMENT_CONFLICT.reject("部门版本或状态已变更，请刷新后重试");
    }

    @Transactional
    public void create(DirectoryCommands.Registration input) {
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
    public void update(AssignmentChange input) {
        ledger.serialize("directory_tree");
        validateAssignment(input.role(), input.departmentId());
        var previous = directory.assignment(input.username());
        if (previous == null || directory.assign(input) == 0) throw invalid("找不到个人账号，内置账号不在此处管理");
        audit.change("基础岗位:" + input.username(), previous.auditMessage(), input.auditMessage());
        audit.management(input.auditMessage());
    }

    private void validateAssignment(String role, Long departmentId) {
        if (role == null || role.equals("admin") || !AccessPolicy.ROLES.contains(role)) throw invalid(
            "请选择非管理员岗位"
        );
        if (departmentId == null || !directory.lockActive(departmentId)) throw invalid("请选择已有部门");
    }

    private BusinessException invalid(String message) {
        return IdentityError.IAM_INVALID_ACCOUNT.reject(message);
    }
}
