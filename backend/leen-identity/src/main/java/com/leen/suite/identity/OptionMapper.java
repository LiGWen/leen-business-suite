package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface OptionMapper extends BaseMapper<OptionMapper.Option> {
    @TableName("system_option")
    record Option(
        @TableId(type = IdType.INPUT) String optionKey,
        String groupKey,
        String label,
        boolean enabled,
        int positionNo,
        long version
    ) {}

    long stamp();
}
