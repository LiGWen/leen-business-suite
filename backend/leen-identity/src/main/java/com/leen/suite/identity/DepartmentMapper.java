package com.leen.suite.identity;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface DepartmentMapper extends BaseMapper<DepartmentEntity> {
    List<DepartmentEntity> archivedDepartments();
    Long lockActive(@Param("id") long id);

    // et 触发更新审计填充；独立绑定原始版本，避免依赖插件回写后的实体版本。
    int changeArchiveState(
        @Param(Constants.ENTITY) DepartmentEntity entity,
        @Param("expected") long expected,
        @Param("archived") boolean archived
    );
}
