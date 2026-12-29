package com.ligwen.suite.ai;

import com.ligwen.suite.kernel.Row;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** 本地知识检索。不访问模型、不使用客服工单，传给模型前只选取一条已发布知识。 */
final class KnowledgeSearch {

    private KnowledgeSearch() {}

    static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** 按相邻两字匹配，标题权重为正文的三倍。同分时保留输入中排在前面的较新条目。 */
    static Row find(String question, List<Row> rows) {
        String query = normalize(question);
        var terms = new HashSet<String>();
        for (int i = 1; i < query.length(); i++) terms.add(query.substring(i - 1, i + 1));
        Row best = null;
        int highestScore = 0;
        for (Row row : rows) {
            if (!row.kind().equals("article") || !row.status().equals("已发布")) continue;
            String title = normalize(row.title());
            String body = normalize(row.detail());
            int score = 0;
            for (String term : terms) {
                if (title.contains(term)) score += 3;
                if (body.contains(term)) score++;
            }
            if (score > highestScore) {
                highestScore = score;
                best = row;
            }
        }
        return best;
    }
}
