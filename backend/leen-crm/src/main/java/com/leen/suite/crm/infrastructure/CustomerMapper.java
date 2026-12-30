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
    default boolean changeMemo(
        long id,
        long version,
        String text,
        boolean adding,
        com.leen.suite.kernel.ResourceAccess.Owners owners
    ) {
        var update = com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaUpdate(CustomerEntity.class)
            .eq(CustomerEntity::getId, id)
            .eq(CustomerEntity::getMemoVersion, version)
            .eq(adding, CustomerEntity::getMemo, "")
            .ne(!adding, CustomerEntity::getMemo, "")
            .in(!owners.unrestricted(), CustomerEntity::getAccountOwner, owners.names())
            .set(CustomerEntity::getMemo, text)
            .setIncrBy(CustomerEntity::getMemoVersion, 1);
        return update(null, update) == 1;
    }

    @Override
    default List<CustomerSummary> search(
        com.leen.suite.kernel.ResourceAccess.Owners owners,
        String keyword,
        int offset,
        int limit
    ) {
        return summaries(owners, keyword, new QueryWindow<>(offset, limit));
    }

    List<CustomerSummary> summaries(
        @Param("owners") com.leen.suite.kernel.ResourceAccess.Owners owners,
        @Param("keyword") String keyword,
        @Param("page") QueryWindow<CustomerSummary> page
    );
}
