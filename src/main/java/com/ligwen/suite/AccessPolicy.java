package com.ligwen.suite;

import com.ligwen.suite.identity.StaffIdentity;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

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

    /** 登录身份与方法参数必须匹配。仅无 HTTP 上下文的内部调用允许用内置岗位名作账号。 */
    static String roleOf(String actor) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null && ROLES.contains(actor)) return actor;
        if (authentication == null || !authentication.isAuthenticated() || !authentication.getName().equals(actor)) {
            throw forbidden();
        }
        if (authentication.getPrincipal() instanceof StaffIdentity staff) return staff.role();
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

    static boolean isSupervisor(String role) {
        return role.equals("admin") || role.equals("manager");
    }

    /** 同岗不代表可以代办。销售跟进、人事变动和采购结算还必须核对原单经办账号。 */
    static void requireOwner(Row row, String actor) {
        if (!roleOf(actor).equals("admin") && !actor.equals(row.owner())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只能操作自己的记录");
        }
    }

    static void requireAction(String actor, String action) {
        if (!actions(roleOf(actor)).contains(action)) throw forbidden();
    }

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "当前账号无权执行此操作");
    }
}
