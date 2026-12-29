package com.leen.suite.manufacturing.repository;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface MaterialPurchaseMapper extends BaseMapper<MaterialPurchaseMapper.Purchase> {
    @TableName("material_purchase")
    record Purchase(@TableId(type = IdType.INPUT) Long purchaseId, long componentId) {}

    String materialCode(@Param("purchaseId") long purchaseId);
}
