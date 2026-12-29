package com.leen.suite.app.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.leen.suite.kernel.Row;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface DocumentMapper extends BaseMapper<DocumentEntity> {
    Long lockDocument(@Param("id") long id);
    String lockDefinition(@Param("scope") String scope);
    Row snapshot(@Param("id") long id);
    List<Row> children(@Param("parentId") long parentId, @Param("kind") String kind);
    List<Row> lookup(@Param("kind") String kind, @Param("title") String title, @Param("status") String status);
    int childUnits(@Param("parentId") long parentId, @Param("kind") String kind);
}
