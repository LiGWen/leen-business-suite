package com.leen.suite.kernel;

import java.util.*;

/** 一次请求内的资源授权。每个资源独立合并账号范围，不能用别的角色的“全部”放大本角色权限。 */
public record ResourceAccess(Map<String, Owners> grants, Set<String> roles) {
    public record Owners(boolean unrestricted, Set<String> names) {
        public Owners {
            names = Set.copyOf(names);
        }

        public static Owners all() {
            return new Owners(true, Set.of());
        }

        public static Owners only(String name) {
            return new Owners(false, Set.of(name));
        }

        public boolean permits(String owner) {
            return unrestricted || (owner != null && names.contains(owner));
        }

        public Owners union(Owners other) {
            if (unrestricted || other.unrestricted) return all();
            var combined = new HashSet<>(names);
            combined.addAll(other.names);
            return new Owners(false, combined);
        }
    }

    public ResourceAccess {
        grants = Map.copyOf(grants);
        roles = Set.copyOf(roles);
    }

    public Owners owners(String key) {
        return grants.getOrDefault(key, new Owners(false, Set.of()));
    }

    public Set<String> keys(String prefix) {
        var result = new TreeSet<String>();
        for (String key : grants.keySet()) if (key.startsWith(prefix)) result.add(key.substring(prefix.length()));
        return result;
    }

    public boolean visible(Row row) {
        return owners("kind:" + row.kind()).permits(row.owner());
    }

    /** 不因排产等共享单据的读取权限一并展示销售客户和合同金额。 */
    public Row present(Row row) {
        if (owners("menu:crm").permits(row.owner()) || owners("menu:erp").permits(row.owner())) return row;
        return row.mask("viewer");
    }
}
