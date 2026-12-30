package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.leen.suite.persistence.AuditedEntity;

/** 归档只用于部门；账号 revision 是会话撤销凭据，不是这里的乐观锁版本。 */
@TableName("department")
class DepartmentEntity extends AuditedEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;
    private Long parentId;

    public Long getParentId() {
        return parentId;
    }

    @Version
    private Long version;

    @TableLogic(value = "false", delval = "true")
    private Boolean archived;

    DepartmentEntity() {}

    DepartmentEntity(String name) {
        this.name = name;
    }

    static DepartmentEntity change(long id, long version, String name) {
        var entity = new DepartmentEntity(name);
        entity.id = id;
        entity.version = version;
        return entity;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Long getVersion() {
        return version;
    }
}
