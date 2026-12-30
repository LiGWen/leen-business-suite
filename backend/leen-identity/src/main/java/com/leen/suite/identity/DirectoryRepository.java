package com.leen.suite.identity;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
class DirectoryRepository {

    private final DepartmentMapper departments;
    private final StaffMapper staff;
    private final DirectoryConverter converter;

    DirectoryRepository(DepartmentMapper departments, StaffMapper staff, DirectoryConverter converter) {
        this.departments = departments;
        this.staff = staff;
        this.converter = converter;
    }

    List<DirectoryView.Department> departments() {
        return converter.departments(
            departments.selectList(Wrappers.lambdaQuery(DepartmentEntity.class).orderByAsc(DepartmentEntity::getId))
        );
    }

    List<DirectoryView.Department> archivedDepartments() {
        return converter.departments(departments.archivedDepartments());
    }

    void addDepartment(String name) {
        departments.insert(new DepartmentEntity(name));
    }

    boolean rename(long id, long version, String name) {
        if (departments.updateById(DepartmentEntity.change(id, version, name)) != 1) return false;
        // 会话中保存了部门名称，只有更名成功才使该部门的旧会话失效。
        staff.update(
            null,
            Wrappers.lambdaUpdate(StaffEntity.class)
                .eq(StaffEntity::getDepartmentId, id)
                .setIncrBy(StaffEntity::getRevision, 1)
        );
        return true;
    }

    boolean lockActive(long id) {
        return departments.lockActive(id) != null;
    }

    boolean hasMembers(long id) {
        return staff.exists(Wrappers.lambdaQuery(StaffEntity.class).eq(StaffEntity::getDepartmentId, id));
    }

    boolean changeArchiveState(long id, long version, boolean archived) {
        return departments.changeArchiveState(DepartmentEntity.change(id, version, null), version, archived) == 1;
    }

    List<DirectoryView.Member> members() {
        var query = Wrappers.lambdaQuery(StaffEntity.class)
            .select(
                StaffEntity::getUsername,
                StaffEntity::getRoleKey,
                StaffEntity::getDepartmentId,
                StaffEntity::getEnabled
            )
            .orderByAsc(StaffEntity::getUsername);
        return converter.members(staff.selectList(query));
    }

    void create(String username, String hash, String role, Long departmentId) {
        staff.insert(new StaffEntity(username, hash, role, departmentId));
    }

    AssignmentChange assignment(String username) {
        var current = staff.selectById(username);
        return current == null
            ? null
            : new AssignmentChange(username, current.getRoleKey(), current.getDepartmentId(), current.getEnabled());
    }

    int assign(AssignmentChange assignment) {
        // 岗位和会话版本原子更新；不能把版本先查出来再加一。
        return staff.update(
            null,
            Wrappers.lambdaUpdate(StaffEntity.class)
                .eq(StaffEntity::getUsername, assignment.username())
                .set(StaffEntity::getRoleKey, assignment.role())
                .set(StaffEntity::getDepartmentId, assignment.departmentId())
                .set(StaffEntity::getEnabled, assignment.enabled())
                .setIncrBy(StaffEntity::getEditVersion, 1)
                .setIncrBy(StaffEntity::getRevision, 1)
        );
    }

    StaffIdentity identity(String username) {
        return staff.authenticateByName(username);
    }
}
