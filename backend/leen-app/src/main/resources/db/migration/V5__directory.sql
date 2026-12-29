-- 组织归属独立于人事档案：录入员工不自动授予登录权限。
CREATE TABLE department (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(80) NOT NULL UNIQUE
);

-- 用户名不可更改，长度不超过 document.owner、event_log.actor 的 40 个字符上限。
CREATE TABLE staff_account (
    username VARCHAR(32) PRIMARY KEY,
    password_hash VARCHAR(100) NOT NULL,
    role_key VARCHAR(24) NOT NULL,
    department_id BIGINT NOT NULL REFERENCES department(id),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    revision BIGINT NOT NULL DEFAULT 1
);

-- 账号可能是内置岗位，或尚不存在的登录名，所以这里不引用 staff_account。
CREATE TABLE identity_event (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username VARCHAR(40) NOT NULL,
    event_type VARCHAR(160) NOT NULL,
    happened_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
