package com.leen.suite.kernel;

import java.util.*;
import org.springframework.security.core.context.SecurityContextHolder;

/** 岗位权限的唯一配置。前端用同一份清单显示入口，写入时仍由服务端独立校验。 */
public final class AccessPolicy {

    private AccessPolicy() {}

    private static final Map<String, Set<String>> OPERATIONS = Map.of(
        "sales",
        Set.of("lead", "win", "lose", "closeOrder", "reply", "follow"),
        "factory",
        Set.of(
            "plan",
            "start",
            "report",
            "repair",
            "fix",
            "replace",
            "product",
            "publish",
            "line",
            "schedule",
            "device",
            "sample",
            "component",
            "assembly"
        ),
        "warehouse",
        Set.of("receive", "ship", "dispatch", "sign", "receiveRaw", "issue"),
        "quality",
        Set.of("inspect", "scrap", "rework"),
        "office",
        Set.of("hire", "leave", "purchase", "arrive", "pay", "transfer", "buyMaterial"),
        "manager",
        Set.of("approve", "deny", "firstPass", "firstDeny", "collect", "processing", "article", "release", "archive"),
        "admin",
        Set.of("policy", "disable", "finalPass", "finalDeny"),
        "viewer",
        Set.of()
    );

    public static final Set<String> ROLES = OPERATIONS.keySet();
    private static final Set<String> SHARED_MODULES = Set.of(
        "crm",
        "mes",
        "qms",
        "wms",
        "eam",
        "oa",
        "hrm",
        "srm",
        "mrp",
        "erp",
        "oms",
        "tms",
        "plm",
        "aps",
        "iot",
        "bpm",
        "ai",
        "bip",
        "bi"
    );

    /** 经办人以服务端登录身份为准，匿名访问或后台无会话调用不得冒用内置账号。 */
    public static String currentActor() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (
            auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof RolePrincipal)
        ) throw forbidden();
        return auth.getName();
    }

    /** 登录身份与方法参数必须匹配。仅无 HTTP 上下文的内部调用允许用内置岗位名作账号。 */
    public static String roleOf(String actor) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null && ROLES.contains(actor)) return actor;
        if (authentication == null || !authentication.isAuthenticated() || !authentication.getName().equals(actor)) {
            throw forbidden();
        }
        if (authentication.getPrincipal() instanceof RolePrincipal staff) return staff.role();
        throw forbidden();
    }

    public static Set<String> actions(String role) {
        if (!ROLES.contains(role)) throw forbidden();
        var granted = new TreeSet<>(OPERATIONS.get(role));
        if (role.equals("admin")) {
            OPERATIONS.values().forEach(granted::addAll);
            // 管理员只能复核，不能代替经理初审。
            granted.removeAll(Set.of("firstPass", "firstDeny"));
        }
        if (!role.equals("viewer")) granted.addAll(Set.of("apply", "ticket"));
        granted.addAll(Set.of("ask", "support"));
        return granted;
    }

    public static Set<String> modules(String role) {
        var modules = new TreeSet<>(SHARED_MODULES);
        if (isSupervisor(role)) modules.add("fin");
        if (role.equals("admin")) modules.add("iam");
        return modules;
    }

    /** 台账是模块内独立的只读权限，不从菜单可见性或写权限推导。 */
    public static Set<String> ledgers(String role) {
        if (isSupervisor(role)) return Set.of("customers", "movements");
        return switch (role) {
            case "sales" -> Set.of("customers");
            case "warehouse" -> Set.of("movements");
            default -> Set.of();
        };
    }

    /** 身份必须先匹配。没有自定义授权时才允许使用内置岗位的权限。 */
    public static ResourceAccess custom(String actor) {
        roleOf(actor);
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : ((RolePrincipal) auth.getPrincipal()).access();
    }

    public static String requireLedger(String actor, String name) {
        String role = roleOf(actor);
        var custom = custom(actor);
        if (
            custom == null ? !ledgers(role).contains(name) : !custom.grants().containsKey("ledger:" + name)
        ) throw forbidden();
        return role;
    }

    public static boolean isSupervisor(String role) {
        return role.equals("admin") || role.equals("manager");
    }

    /** 同岗不代表可以代办。销售跟进、人事变动和采购结算还必须核对原单经办账号。 */
    public static void requireOwner(Row row, String actor) {
        if (!roleOf(actor).equals("admin") && !actor.equals(row.owner())) {
            throw CommonError.FORBIDDEN.reject("只能操作自己的记录");
        }
    }

    /** 主单和表单显式指定的关联单据都要在动作范围内。 */
    public static void requireTarget(String actor, String action, Row target) {
        var custom = custom(actor);
        if (custom != null && (!custom.visible(target) || !custom.owners("action:" + action).permits(target.owner()))) {
            throw CommonError.FORBIDDEN.reject("目标单据不在授权范围内");
        }
    }

    public static void requireAction(String actor, String action) {
        var grants = custom(actor);
        if (
            grants == null ? !actions(roleOf(actor)).contains(action) : !grants.grants().containsKey("action:" + action)
        ) throw forbidden();
    }

    private static BusinessException forbidden() {
        return CommonError.FORBIDDEN.reject("当前账号无权执行此操作");
    }
}
