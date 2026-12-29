package com.leen.suite.kernel;

import jakarta.validation.constraints.*;

/** HTTP 查询契约。旧版 GET 和新版 JSON 共用默认值与边界。 */
public record PageQuery(
    @Size(max = 120, message = "关键词不能超过 120 字") String keyword,
    @Min(value = 1, message = "页码从 1 开始") @Max(value = 1000000, message = "页码过大") Integer page
) {
    public PageQuery {
        keyword = keyword == null ? "" : keyword;
        page = page == null ? 1 : page;
    }
}
