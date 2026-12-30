package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface PositionMapper extends BaseMapper<PositionMapper.Position> {
    @TableName("staff_position")
    record Position(@TableId(type = IdType.INPUT) String code, String label, boolean enabled) {}
}
