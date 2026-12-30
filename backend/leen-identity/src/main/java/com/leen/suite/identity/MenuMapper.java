package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface MenuMapper extends BaseMapper<MenuMapper.Menu> {
    @TableName("access_menu")
    record Menu(
        @TableId(type = IdType.INPUT) String moduleKey,
        String label,
        String category,
        String routePath,
        int positionNo,
        long version
    ) {}
}
