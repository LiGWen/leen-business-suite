ALTER TABLE department ADD COLUMN parent_id BIGINT REFERENCES department(id);
CREATE INDEX ix_department_parent ON department(parent_id);
CREATE TABLE staff_position (
    code VARCHAR(32) PRIMARY KEY,
    label VARCHAR(60) NOT NULL UNIQUE,
    enabled BOOLEAN NOT NULL
);
ALTER TABLE staff_account ADD COLUMN display_name VARCHAR(60);
ALTER TABLE staff_account ADD COLUMN contact VARCHAR(100);
ALTER TABLE staff_account ADD COLUMN position_code VARCHAR(32) REFERENCES staff_position(code);
COMMENT ON COLUMN department.parent_id IS '上级部门，空表示根节点';
COMMENT ON TABLE staff_position IS '组织岗位，不直接授予业务权限';
COMMENT ON COLUMN staff_position.code IS '岗位编码';
COMMENT ON COLUMN staff_position.label IS '岗位名称';
COMMENT ON COLUMN staff_position.enabled IS '是否允许分配';
COMMENT ON COLUMN staff_account.display_name IS '人员姓名';
COMMENT ON COLUMN staff_account.contact IS '工作联系方式，仅管理员可读';
COMMENT ON COLUMN staff_account.position_code IS '人员所属组织岗位';
INSERT INTO definition_lock(scope_name) VALUES ('directory_tree');
