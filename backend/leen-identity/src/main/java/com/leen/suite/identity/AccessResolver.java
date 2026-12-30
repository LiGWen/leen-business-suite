package com.leen.suite.identity;

import com.leen.suite.kernel.ResourceAccess;
import com.leen.suite.kernel.ResourceAccess.Owners;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 只为当前请求计算授权，不把部门成员列表保存在会话。调动其他员工后，下一次查询按新归属执行。 */
@Service
class AccessResolver {

    private final AccessMapper mapper;

    AccessResolver(AccessMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StaffIdentity resolve(StaffIdentity staff) {
        if (staff.revision() == 0) return staff;
        var account = mapper.account(staff.getUsername());
        if (account == null || account.revision() != staff.revision()) return null;
        if (!account.customAccess()) return staff;
        var grants = new HashMap<String, Owners>();
        var roles = new TreeSet<String>();
        var scopes = new HashMap<String, Owners>();
        for (var row : mapper.effective(account.username())) {
            var owners = scopes.computeIfAbsent(row.scopeKey(), key -> scope(account, key));
            roles.add(row.code());
            grants.merge(row.permissionKey(), owners, Owners::union);
        }
        if (!staff.role().equals("manager")) {
            grants.remove("action:firstPass");
            grants.remove("action:firstDeny");
        }
        for (var screen : AccessCatalog.SCREENS) {
            var owners = grants.get("menu:" + screen.key());
            if (owners != null) for (String kind : screen.records())
                grants.merge("kind:" + kind, owners, Owners::union);
        }
        return staff.scoped(new ResourceAccess(grants, roles));
    }

    private Owners scope(AccessMapper.Member member, String key) {
        if (key.equals("ALL")) return Owners.all();
        if (key.equals("SELF")) return Owners.only(member.username());
        Set<Long> units = new HashSet<>();
        units.add(member.departmentId());
        if (key.equals("TREE")) {
            var children = new HashMap<Long, List<Long>>();
            for (var row : mapper.branches())
                if (row.parentId() != null) children
                    .computeIfAbsent(row.parentId(), k -> new ArrayList<>())
                    .add(row.id());
            var pending = new ArrayDeque<>(units);
            while (!pending.isEmpty()) {
                for (Long id : children.getOrDefault(pending.remove(), List.of())) if (units.add(id)) pending.add(id);
            }
        }
        Set<String> names = new HashSet<>();
        for (var person : mapper.people()) if (units.contains(person.departmentId())) names.add(person.username());
        return new Owners(false, names);
    }
}
