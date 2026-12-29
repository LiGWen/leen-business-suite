package com.leen.suite.manufacturing.repository;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface ReservationMapper extends BaseMapper<ReservationMapper.Reservation> {
    @TableName("reservation")
    record Reservation(
        @TableId(type = IdType.INPUT) Long workId,
        long lineId,
        long revisionId,
        LocalDate startDay,
        LocalDate endDay
    ) {}

    List<WorkOrders.Capacity> capacities();
}
