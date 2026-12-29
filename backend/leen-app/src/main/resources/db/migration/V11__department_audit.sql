-- V10 及以前的部门没有可信的经办人和时间，保留 NULL，不伪造为本次升级人。
ALTER TABLE department ADD COLUMN created_by VARCHAR(40);
ALTER TABLE department ADD COLUMN created_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE department ADD COLUMN updated_by VARCHAR(40);
ALTER TABLE department ADD COLUMN updated_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE department ADD COLUMN version BIGINT NOT NULL DEFAULT 1;
ALTER TABLE department ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN department.created_by IS '创建账号；升级前未记录时为空';
COMMENT ON COLUMN department.created_at IS '创建时间；升级前未记录时为空';
COMMENT ON COLUMN department.updated_by IS '最近变更账号，含归档与恢复；未知时为空';
COMMENT ON COLUMN department.updated_at IS '最近变更时间；未知时为空';
COMMENT ON COLUMN department.version IS '并发修改版本，从 1 开始，每次变更加一';
COMMENT ON COLUMN department.archived IS '是否归档；归档后保留原编号和唯一名称，不可分配账号';
