package com.leen.suite.persistence;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

/** 按调用方的实际偏移分页。多读的探测行不计入翻页步长，且无需 COUNT。 */
public final class QueryWindow<T> extends Page<T> {

    private final long start;

    public QueryWindow(int offset, int limit) {
        super(1, limit, false);
        if (offset < 0 || limit <= 0) throw new IllegalArgumentException("分页范围无效");
        start = offset;
    }

    @Override
    public long offset() {
        return start;
    }
}
