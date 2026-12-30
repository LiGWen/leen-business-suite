package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** 密码摘要不参与普通查询。认证所需的敏感字段仅由登录映射显式读取。 */
@TableName("staff_account")
class StaffEntity {

    @TableId(type = IdType.INPUT)
    private String username;

    @TableField(select = false)
    private String passwordHash;

    private String roleKey;
    private String displayName;
    private String contact;
    private String positionCode;

    public String getDisplayName() {
        return displayName;
    }

    public String getContact() {
        return contact;
    }

    public String getPositionCode() {
        return positionCode;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    private Long departmentId;
    private Boolean enabled;
    private Long revision;
    private Long editVersion;

    public Long getEditVersion() {
        return editVersion;
    }

    StaffEntity() {}

    StaffEntity(String username, String hash, String role, Long departmentId) {
        this.username = username;
        this.passwordHash = hash;
        this.roleKey = role;
        this.departmentId = departmentId;
    }

    public String getUsername() {
        return username;
    }

    public String getRoleKey() {
        return roleKey;
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public Long getRevision() {
        return revision;
    }
}
