package com.leen.suite.finance;

import java.math.BigDecimal;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.session.ResultHandler;

@Mapper
interface FinanceMapper {
    record PostingEvent(String action, long recordId) {}

    BigDecimal payments(@Param("parentId") long parentId, @Param("kind") String kind);
    void replay(ResultHandler<PostingEvent> handler);
}
