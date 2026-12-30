-- 内置岗位仍为未分配自定义角色时的兼容策略。自定义授权替换而非叠加旧权限。
INSERT INTO definition_lock(scope_name) VALUES ('access_policy');
ALTER TABLE staff_account ADD COLUMN edit_version BIGINT NOT NULL DEFAULT 1;
COMMENT ON COLUMN staff_account.edit_version IS '管理表单并发版本，独立于会话失效版本';
ALTER TABLE crm_customer ADD COLUMN memo VARCHAR(160) NOT NULL DEFAULT '';
ALTER TABLE crm_customer ADD COLUMN memo_version BIGINT NOT NULL DEFAULT 1;
COMMENT ON COLUMN crm_customer.memo IS '客户备注，清除不影响历史商机和订单';
COMMENT ON COLUMN crm_customer.memo_version IS '客户备注编辑版本，清除后保留版本';
ALTER TABLE staff_account ADD COLUMN custom_access BOOLEAN NOT NULL DEFAULT FALSE;
COMMENT ON COLUMN staff_account.custom_access IS '使用自定义权限，撤销最后一个角色也不回退旧权限';
CREATE TABLE access_role (
    code VARCHAR(32) PRIMARY KEY,
    label VARCHAR(60) NOT NULL UNIQUE,
    scope_key VARCHAR(16) NOT NULL CHECK (scope_key IN ('SELF','DEPARTMENT','TREE','ALL')),
    enabled BOOLEAN NOT NULL,
    version BIGINT NOT NULL DEFAULT 1
);
CREATE TABLE access_permission (
    role_code VARCHAR(32) NOT NULL REFERENCES access_role(code),
    permission_key VARCHAR(64) NOT NULL,
    PRIMARY KEY (role_code, permission_key)
);
CREATE TABLE staff_role (
    username VARCHAR(32) NOT NULL REFERENCES staff_account(username) ON DELETE CASCADE,
    role_code VARCHAR(32) NOT NULL REFERENCES access_role(code),
    PRIMARY KEY(username,role_code)
);
CREATE INDEX ix_staff_role_code ON staff_role(role_code);
CREATE TABLE access_menu (
    module_key VARCHAR(16) PRIMARY KEY,
    label VARCHAR(40) NOT NULL,
    category VARCHAR(40) NOT NULL,
    route_path VARCHAR(48) NOT NULL UNIQUE,
    position_no INTEGER NOT NULL,
    version BIGINT NOT NULL DEFAULT 1
);
CREATE TABLE access_change (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor VARCHAR(40) NOT NULL,
    target_key VARCHAR(100) NOT NULL,
    previous_value TEXT NOT NULL,
    current_value TEXT NOT NULL,
    changed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE access_role IS '可分配给个人账号的业务角色';
COMMENT ON COLUMN access_role.code IS '不可改名的角色编码';
COMMENT ON COLUMN access_role.label IS '角色名称';
COMMENT ON COLUMN access_role.scope_key IS '该角色所授资源的可见范围';
COMMENT ON COLUMN access_role.enabled IS '停用保留绑定但不授权';
COMMENT ON COLUMN access_role.version IS '策略编辑版本';
COMMENT ON TABLE access_permission IS '角色可用的菜单、动作和台账';
COMMENT ON COLUMN access_permission.role_code IS '角色编码';
COMMENT ON COLUMN access_permission.permission_key IS '服务端注册的资源标识';
COMMENT ON TABLE staff_role IS '个人账号与自定义角色的多对多关系';
COMMENT ON COLUMN staff_role.username IS '个人账号';
COMMENT ON COLUMN staff_role.role_code IS '业务角色编码';
COMMENT ON TABLE access_menu IS '已注册页面的导航配置';
COMMENT ON COLUMN access_menu.module_key IS '受信任模块标识';
COMMENT ON COLUMN access_menu.label IS '页面名称';
COMMENT ON COLUMN access_menu.category IS '上级导航目录';
COMMENT ON COLUMN access_menu.route_path IS '工作台内部哈希路径';
COMMENT ON COLUMN access_menu.position_no IS '导航顺序';
COMMENT ON COLUMN access_menu.version IS '菜单编辑版本';
COMMENT ON TABLE access_change IS '管理授权历史，随授权事务一并写入';
COMMENT ON COLUMN access_change.id IS '记录编号';
COMMENT ON COLUMN access_change.actor IS '授权人账号';
COMMENT ON COLUMN access_change.target_key IS '角色、账号或菜单及其标识';
COMMENT ON COLUMN access_change.previous_value IS '修改前授权摘要';
COMMENT ON COLUMN access_change.current_value IS '修改后授权摘要';
COMMENT ON COLUMN access_change.changed_at IS '变更时间';
