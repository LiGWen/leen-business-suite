package com.leen.suite.kernel;

import java.util.List;

/** 多读一行判断是否还有下一页，避免再查一次总数。调用方负责授权与稳定排序。 */
public record LedgerPage<T>(List<T> records, boolean more) {
    private static final int SIZE = 10;

    @FunctionalInterface
    public interface Reader<T> {
        List<T> read(String keyword, int offset, int limit);
    }

    public static <T> LedgerPage<T> search(PageQuery query, Reader<T> reader) {
        String keyword = query.keyword();
        int page = query.page();
        if (keyword.length() > 120 || page < 1 || page > 1_000_000) throw Command.invalid("请检查页码和搜索关键词");
        var rows = reader.read(keyword.strip(), (page - 1) * SIZE, SIZE + 1);
        return new LedgerPage<>(rows.stream().limit(SIZE).toList(), rows.size() > SIZE);
    }
}
