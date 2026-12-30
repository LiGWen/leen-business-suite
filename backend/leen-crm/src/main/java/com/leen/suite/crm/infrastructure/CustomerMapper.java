package com.leen.suite.crm.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.leen.suite.crm.domain.CustomerSummary;
import com.leen.suite.crm.repository.CustomerDirectory;
import com.leen.suite.persistence.QueryWindow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 分页插件只出现在基础设施层，调用方仍依赖 CustomerDirectory。 */
@Mapper
interface CustomerMapper extends BaseMapper<CustomerEntity>, CustomerDirectory {
    /** 并发建档由数据库唯一键仲裁，返回 0 表示已存在。 */
    int insertIfAbsent(CustomerEntity customer);

    @Override
    default List<CustomerSummary> search(String actor, boolean supervisor, String keyword, int offset, int limit) {
        return summaries(actor, supervisor, keyword, new QueryWindow<>(offset, limit));
    }

    List<CustomerSummary> summaries(
        @Param("actor") String actor,
        @Param("supervisor") boolean supervisor,
        @Param("keyword") String keyword,
        @Param("page") QueryWindow<CustomerSummary> page
    );
}
