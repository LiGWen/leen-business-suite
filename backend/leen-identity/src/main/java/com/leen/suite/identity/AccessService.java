package com.leen.suite.identity;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.leen.suite.kernel.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 管理写操作共享短事务锁，确保角色改权与账号绑定不会相互漏掉会话失效。 */
@Service
class AccessService {

    private final AccessMapper access;
    private final MenuMapper menus;
    private final ChangeMapper changes;
    private final Ledger ledger;
    private final IdentityAudit audit;

    private final AdminViews views;

    AccessService(
        AccessMapper access,
        MenuMapper menus,
        ChangeMapper changes,
        Ledger ledger,
        IdentityAudit audit,
        AdminViews views
    ) {
        this.views = views;
        this.access = access;
        this.menus = menus;
        this.changes = changes;
        this.ledger = ledger;
        this.audit = audit;
    }

    record State(
        Map<String, List<String>> catalog,
        List<AdminViews.Role> roles,
        List<AccessMapper.Grant> grants,
        List<AccessMapper.AccountEdit> users,
        List<AccessMapper.Binding> bindings,
        List<AdminViews.Menu> menus,
        List<AdminViews.Change> history
    ) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public State read() {
        var recent = changes.selectPage(
            new Page<>(1, 100, false),
            Wrappers.<ChangeMapper.Change>query().orderByDesc("id")
        );
        return new State(
            AccessCatalog.catalog(),
            views.roles(access.selectList(Wrappers.<AccessMapper.Role>query().orderByAsc("code"))),
            access.grants(),
            access.accounts(),
            access.bindings(),
            views.menus(menus.selectList(null)),
            views.changes(recent.getRecords())
        );
    }

    @Transactional
    public void save(AccessController.RoleInput input) {
        if (AccessPolicy.ROLES.contains(input.code()) || !AccessCatalog.valid(input.permissions())) {
            throw Command.invalid("请使用独立角色编码，并为每个按钮或台账选择所属菜单");
        }
        ledger.serialize("access_policy");
        var old = access.selectById(input.code());
        if ((old == null ? 0 : old.version()) != input.version()) throw stale();
        var before = access
            .grants()
            .stream()
            .filter(g -> g.roleCode().equals(input.code()))
            .map(AccessMapper.Grant::permissionKey)
            .toList();
        var role = new AccessMapper.Role(
            input.code(),
            input.label().strip(),
            input.scopeKey(),
            input.enabled(),
            input.version() + 1
        );
        try {
            if (old == null) access.insert(role);
            else access.updateById(role);
        } catch (DuplicateKeyException duplicate) {
            throw Command.invalid("角色名称已存在");
        }
        access.clearGrants(input.code());
        access.grantResources(input.code(), input.permissions());
        access.invalidate(input.code());
        trace("角色:" + input.code(), describe(old, before), describe(role, input.permissions()));
    }

    private String describe(AccessMapper.Role role, Collection<String> keys) {
        return role == null
            ? "未创建"
            : role.label() + " / " + role.scopeKey() + (role.enabled() ? " 启用 " : " 停用 ") + new TreeSet<>(keys);
    }

    @Transactional
    public void assign(String username, AccessController.Assignment input) {
        ledger.serialize("access_policy");
        var user = access
            .accounts()
            .stream()
            .filter(a -> a.username().equals(username))
            .findFirst()
            .orElseThrow(() -> Command.invalid("仅可分配个人账号"));
        if (!input.customAccess() && !input.roles().isEmpty()) throw Command.invalid("使用基础岗位时请移除自定义角色");
        var available = new HashSet<String>();
        for (var role : access.selectList(null)) available.add(role.code());
        if (!available.containsAll(input.roles())) throw Command.invalid("包含未注册角色");
        var old = access
            .bindings()
            .stream()
            .filter(b -> b.username().equals(username))
            .map(AccessMapper.Binding::roleCode)
            .toList();
        if (access.setMode(username, input.version(), input.customAccess()) != 1) throw stale();
        access.clearBindings(username);
        if (!input.roles().isEmpty()) access.bindRoles(username, input.roles());
        trace(
            "账号:" + username,
            user.customAccess() ? old.toString() : "基础岗位",
            input.customAccess() ? new TreeSet<>(input.roles()).toString() : "基础岗位"
        );
    }

    @Transactional
    public void menu(AccessController.MenuInput input) {
        var module = input.moduleKey();
        if (!AccessCatalog.catalog().containsKey(module)) throw Command.invalid("仅可配置已注册的业务页面");
        String path = input.routePath().substring(1);
        if (!path.equals(module) && AccessPolicy.modules("admin").contains(path)) throw Command.invalid(
            "不能占用其他模块的默认路径"
        );
        ledger.serialize("access_policy");
        var old = menus.selectById(module);
        if ((old == null ? 0 : old.version()) != input.version()) throw stale();
        var menu = new MenuMapper.Menu(
            module,
            input.label().strip(),
            input.category().strip(),
            input.routePath(),
            input.positionNo(),
            input.version() + 1
        );
        try {
            if (old == null) menus.insert(menu);
            else menus.updateById(menu);
        } catch (DuplicateKeyException duplicate) {
            throw Command.invalid("该内部路径已被占用");
        }
        trace("菜单:" + module, old == null ? "默认导航" : old.toString(), menu.toString());
    }

    private BusinessException stale() {
        return CommonError.DOCUMENT_CONFLICT.reject("配置或账号已变更，请重新加载后编辑");
    }

    private void trace(String target, String before, String after) {
        audit.change(target, before, after);
        audit.management("权限变更 " + target);
    }
}
