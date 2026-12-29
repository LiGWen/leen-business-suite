package com.ligwen.suite.manufacturing;

import com.ligwen.suite.kernel.Command;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** 按固定版本展开多级物料清单。缓存只在一次查询或排产中复用，避免同一子件被重复展开。 */
final class BillOfMaterials {

    private record Line(String code, int units, Long child) {}

    private record Recipe(Map<String, Integer> parts, Set<String> products, int depth) {}

    private final Map<Long, List<Line>> lines = new HashMap<>();
    private final Map<Long, String> names = new HashMap<>();
    private final Map<Long, Recipe> cache = new HashMap<>();

    BillOfMaterials(JdbcTemplate db) {
        db.query(
            """
            select p.id,p.title,l.title,l.qty,b.revision_id from document p
            join document l on l.parent_id=p.id and l.kind in ('component','assembly')
            left join bom_link b on b.assembly_id=l.id where p.kind='product' order by l.id""",
            rs -> {
                long id = rs.getLong(1);
                names.put(id, rs.getString(2));
                lines
                    .computeIfAbsent(id, k -> new ArrayList<>())
                    .add(new Line(rs.getString(3), rs.getInt(4), rs.getObject(5, Long.class)));
            }
        );
    }

    Map<String, Integer> parts(long revision) {
        return expand(revision, 1).parts();
    }

    private Recipe expand(long id, int level) {
        if (level > 8) throw Command.invalid("产品清单最多 8 层");
        if (cache.containsKey(id)) return cache.get(id);
        Map<String, Integer> parts = new TreeMap<>();
        Set<String> products = new HashSet<>();
        int depth = 1;
        for (Line line : lines.getOrDefault(id, List.of())) {
            if (line.child() == null) {
                add(parts, line.code(), line.units());
            } else {
                Recipe child = expand(line.child(), level + 1);
                if (child.parts().isEmpty()) throw Command.invalid("子件必须有结构化用料");
                products.addAll(child.products());
                depth = Math.max(depth, child.depth() + 1);
                child.parts().forEach((code, qty) -> add(parts, code, (long) qty * line.units()));
            }
        }
        // 命中缓存时不会继续递归，仍须用子树深度校验完整路径，避免从更深层复用时超限。
        if (depth > 8) throw Command.invalid("产品清单最多 8 层");
        if (!products.add(names.get(id))) throw Command.invalid("清单不能直接或间接引用同名产品");
        Recipe result = new Recipe(parts, products, depth);
        cache.put(id, result);
        return result;
    }

    private static void add(Map<String, Integer> parts, String code, long units) {
        long total = parts.getOrDefault(code, 0) + units;
        if (total > 1000000) throw Command.invalid(code + " 展开后单件用量超过 100 万");
        parts.put(code, (int) total);
    }
}
