package com.leen.suite.crm.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.leen.suite.crm.domain.CustomerSummary;
import com.leen.suite.crm.repository.CustomerDirectory;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 只读端口直接由 Mapper 实现，调用方仅依赖 CustomerDirectory。 */
@Mapper
interface CustomerMapper extends BaseMapper<CustomerEntity>, CustomerDirectory {
    @Override
    List<CustomerSummary> search(
        @Param("actor") String actor,
        @Param("supervisor") boolean supervisor,
        @Param("keyword") String keyword,
        @Param("offset") int offset,
        @Param("limit") int limit
    );
}
