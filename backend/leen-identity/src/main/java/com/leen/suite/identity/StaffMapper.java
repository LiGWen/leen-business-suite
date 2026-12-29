package com.leen.suite.identity;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface StaffMapper extends BaseMapper<StaffEntity> {
    StaffIdentity authenticateByName(@Param("username") String username);
}
