package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.*;

/** 单表写入由 BaseMapper 完成。关系表使用复合主键，按所属账号或角色整体替换。 */
@Mapper
interface AccessMapper extends BaseMapper<AccessMapper.Role> {
    @TableName("access_role")
    record Role(
        @TableId(type = IdType.INPUT) String code,
        String label,
        String scopeKey,
        boolean enabled,
        long version
    ) {}

    record Grant(String roleCode, String permissionKey) {}

    record Binding(String username, String roleCode) {}

    List<Grant> grants();
    List<Binding> bindings();
    int grantResources(@Param("role") String role, @Param("keys") java.util.Set<String> keys);
    int bindRoles(@Param("username") String username, @Param("roles") java.util.Set<String> roles);

    record Member(String username, boolean customAccess, long revision, Long departmentId) {}

    record Person(String username, long departmentId) {}

    record Branch(long id, Long parentId) {}

    record Effective(String code, String scopeKey, String permissionKey) {}

    List<Effective> effective(@Param("username") String username);

    record AccountEdit(String username, boolean customAccess, long version) {}

    List<AccountEdit> accounts();
    Member account(@Param("username") String username);
    List<Person> people();
    List<Branch> branches();
    int setMode(@Param("username") String username, @Param("version") long version, @Param("custom") boolean custom);
    int invalidate(@Param("role") String role);
    int clearGrants(@Param("role") String role);
    int clearBindings(@Param("username") String username);
}
