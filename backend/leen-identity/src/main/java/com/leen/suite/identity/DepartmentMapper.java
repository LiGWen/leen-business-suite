package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface DepartmentMapper extends BaseMapper<DepartmentMapper.DepartmentEntity> {
    @TableName("department")
    class DepartmentEntity {

        @TableId(type = IdType.AUTO)
        private Long id;

        private String name;

        DepartmentEntity() {}

        DepartmentEntity(String name) {
            this.name = name;
        }

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }
}
