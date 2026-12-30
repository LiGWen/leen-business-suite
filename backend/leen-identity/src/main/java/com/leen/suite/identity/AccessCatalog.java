package com.leen.suite.identity;

import java.util.*;

/** 页面和动作必须先由代码注册。数据库只能改显示与内部路径，不能指定组件、外部地址或管理员能力。 */
final class AccessCatalog {

    private AccessCatalog() {}

    record Screen(String key, String kinds, String buttons) {
        List<String> records() {
            return kinds.isEmpty() ? List.of() : List.of(kinds.split(" "));
        }

        List<String> resources() {
            var keys = new ArrayList<String>();
            keys.add("menu:" + key);
            if (!buttons.isEmpty()) for (String action : buttons.split(" ")) keys.add("action:" + action);
            if (key.equals("crm")) keys.addAll(
                List.of(
                    "ledger:customers",
                    "button:memoAdd",
                    "button:memoEdit",
                    "button:memoDelete",
                    "button:exportCustomers"
                )
            );
            if (key.equals("wms")) keys.add("ledger:movements");
            return keys;
        }
    }

    // 管理、终审、双审策略和全账成本仍为受保护能力。经营分析只汇总其他页面已获准的单据。
    static final List<Screen> SCREENS = List.of(
        new Screen("crm", "lead order contact", "lead follow win lose"),
        new Screen("mes", "order work batch reject", "plan start report replace"),
        new Screen("qms", "batch lot reject", "inspect scrap rework"),
        new Screen("wms", "lot shipment raw work allocation", "receive ship receiveRaw issue"),
        new Screen("eam", "repair", "repair fix"),
        new Screen("oa", "expense", "apply"),
        new Screen("hrm", "employee transfer", "hire transfer leave"),
        new Screen("srm", "purchase", "purchase arrive"),
        new Screen("mrp", "component raw allocation", "buyMaterial"),
        new Screen("erp", "order purchase receipt payment", "collect pay"),
        new Screen("oms", "order", "closeOrder"),
        new Screen("tms", "shipment freight", "dispatch sign"),
        new Screen("plm", "product component assembly", "product component assembly publish"),
        new Screen("aps", "line order work", "line schedule"),
        new Screen("iot", "device reading repair", "device sample"),
        new Screen("bpm", "policy expense purchase", ""),
        new Screen("ai", "article ticket", "article release archive ticket reply support"),
        new Screen("bip", "expense purchase", "approve deny firstPass firstDeny"),
        new Screen("bi", "", "ask")
    );

    static Map<String, List<String>> catalog() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (var screen : SCREENS) result.put(screen.key(), screen.resources());
        return result;
    }

    static boolean valid(Set<String> grants) {
        var allowed = new HashSet<String>();
        for (var screen : SCREENS) if (grants.contains("menu:" + screen.key())) allowed.addAll(screen.resources());
        if (
            grants.stream().anyMatch(key -> key.startsWith("button:")) && !grants.contains("ledger:customers")
        ) return false;
        return !allowed.isEmpty() && allowed.containsAll(grants);
    }
}
