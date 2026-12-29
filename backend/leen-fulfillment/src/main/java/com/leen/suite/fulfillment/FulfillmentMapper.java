package com.leen.suite.fulfillment;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface FulfillmentMapper {
    long signedUnits(@Param("orderId") long orderId);
}
