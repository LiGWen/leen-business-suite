package com.leen.suite.manufacturing.repository;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface RecipeMapper extends BaseMapper<RecipeMapper.Recipe> {
    @TableName("work_recipe")
    record Recipe(@TableId(type = IdType.INPUT) Long workId, long productId, Long sourceReject) {}
}
