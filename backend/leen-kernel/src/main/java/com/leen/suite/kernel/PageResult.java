package com.leen.suite.kernel;

import java.util.List;

/** 多读一行判断下一页，避免 COUNT。页大小不含探测行，调用方负责授权与稳定排序。 */
public record PageResult<T>(List<T> records, boolean more, int page, int size) {
    private static final int SIZE = 10;

    @FunctionalInterface
    public interface Reader<T> {
        List<T> read(String keyword, int offset, int limit);
    }

    public static <T> PageResult<T> search(PageQuery query, Reader<T> reader) {
        String keyword = query.keyword();
        int page = query.page();
        if (keyword.length() > 120 || page < 1 || page > 1_000_000) throw CommonError.VALIDATION.reject(
            "请检查页码和搜索关键词"
        );
        var rows = reader.read(keyword.strip(), (page - 1) * SIZE, SIZE + 1);
        return new PageResult<>(rows.stream().limit(SIZE).toList(), rows.size() > SIZE, page, SIZE);
    }
}
