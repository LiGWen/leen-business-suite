package com.leen.suite.manufacturing.repository;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface WorkOrderMapper extends BaseMapper<WorkOrderMapper.WorkOrder> {
    @TableName("mes_work_order")
    record WorkOrder(
        @TableId(type = IdType.INPUT) Long documentId,
        long orderId,
        String productName,
        int plannedUnits
    ) {}
}
