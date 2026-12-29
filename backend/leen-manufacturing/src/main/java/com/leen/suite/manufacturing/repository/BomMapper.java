package com.leen.suite.manufacturing.repository;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface BomMapper extends BaseMapper<BomMapper.Link> {
    @TableName("bom_link")
    record Link(@TableId(type = IdType.INPUT) Long assemblyId, long revisionId) {}

    List<MaterialRepository.Part> parts();
    int versionCount(@Param("name") String name);
}
