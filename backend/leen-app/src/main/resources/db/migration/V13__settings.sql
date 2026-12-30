CREATE TABLE system_option (
    option_key VARCHAR(90) PRIMARY KEY,
    group_key VARCHAR(32) NOT NULL,
    label VARCHAR(120) NOT NULL,
    enabled BOOLEAN NOT NULL,
    position_no INTEGER NOT NULL,
    version BIGINT NOT NULL DEFAULT 1
);
COMMENT ON TABLE system_option IS '可公开的系统参数、字典类型和字典项，不存储密钥';
COMMENT ON COLUMN system_option.option_key IS '资源键，按类型和编码唯一';
COMMENT ON COLUMN system_option.group_key IS '参数、类型或所属字典编码';
COMMENT ON COLUMN system_option.label IS '展示名称或参数值';
COMMENT ON COLUMN system_option.enabled IS '是否启用';
COMMENT ON COLUMN system_option.position_no IS '同组排序';
COMMENT ON COLUMN system_option.version IS '配置版本，更新时用于并发校验和缓存失效';
INSERT INTO system_option(option_key,group_key,label,enabled,position_no) VALUES
('param:title','param','Leen 智造',TRUE,0),('param:notice','param','',TRUE,1),
('param:expenseLimit','param','0',TRUE,2),('type:expense','type','报销事由',TRUE,0),
('expense:travel','expense','差旅费',TRUE,1),('expense:office','expense','办公用品',TRUE,2);
INSERT INTO definition_lock(scope_name) VALUES ('system_option');
