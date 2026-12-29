package com.leen.suite.crm.infrastructure;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.math.BigDecimal;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface OpportunityMapper extends BaseMapper<OpportunityMapper.Quote> {
    @TableName("crm_opportunity")
    record Quote(
        @TableId(type = IdType.INPUT) Long documentId,
        long customerId,
        String productName,
        int units,
        BigDecimal quotedAmount
    ) {}

    int convert(@Param("orderId") long orderId, @Param("opportunityId") long opportunityId);
}
