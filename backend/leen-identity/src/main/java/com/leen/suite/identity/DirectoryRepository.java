package com.leen.suite.identity;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
class DirectoryRepository {

    private final DepartmentMapper departments;
    private final StaffMapper staff;

    DirectoryRepository(DepartmentMapper departments, StaffMapper staff) {
        this.departments = departments;
        this.staff = staff;
    }

    List<DirectoryView.Department> departments() {
        return departments
            .selectList(Wrappers.lambdaQuery(DepartmentEntity.class).orderByAsc(DepartmentEntity::getId))
            .stream()
            .map(DirectoryRepository::view)
            .toList();
    }

    List<DirectoryView.Department> archivedDepartments() {
        return departments.archivedDepartments().stream().map(DirectoryRepository::view).toList();
    }

    private static DirectoryView.Department view(DepartmentEntity d) {
        return new DirectoryView.Department(
            d.getId(),
            d.getName(),
            d.getVersion(),
            d.getCreatedBy(),
            d.getCreatedAt(),
            d.getUpdatedBy(),
            d.getUpdatedAt()
        );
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
        return staff
            .selectList(query)
            .stream()
            .map(a -> new DirectoryView.Member(a.getUsername(), a.getRoleKey(), a.getDepartmentId(), a.getEnabled()))
            .toList();
    }

    void create(String username, String hash, String role, Long departmentId) {
        staff.insert(new StaffEntity(username, hash, role, departmentId));
    }

    int assign(String username, DirectoryRequests.Assignment assignment) {
        // 岗位和会话版本原子更新；不能把版本先查出来再加一。
        return staff.update(
            null,
            Wrappers.lambdaUpdate(StaffEntity.class)
                .eq(StaffEntity::getUsername, username)
                .set(StaffEntity::getRoleKey, assignment.role())
                .set(StaffEntity::getDepartmentId, assignment.departmentId())
                .set(StaffEntity::getEnabled, assignment.enabled())
                .setIncrBy(StaffEntity::getRevision, 1)
        );
    }

    StaffIdentity identity(String username) {
        return staff.authenticateByName(username);
    }

    boolean current(StaffIdentity account) {
        return staff.exists(
            Wrappers.lambdaQuery(StaffEntity.class)
                .eq(StaffEntity::getUsername, account.getUsername())
                .eq(StaffEntity::getEnabled, true)
                .eq(StaffEntity::getRevision, account.revision())
        );
    }
}
