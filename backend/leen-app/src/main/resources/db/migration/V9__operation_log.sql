-- 仅保存请求元数据，业务事实仍以 event_log 和 identity_event 为准。
CREATE TABLE operation_log (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id VARCHAR(36) NOT NULL UNIQUE,
    actor VARCHAR(40) NOT NULL,
    operation_key VARCHAR(80) NOT NULL,
    http_status INTEGER NOT NULL CHECK (http_status BETWEEN 100 AND 599),
    duration_ms BIGINT NOT NULL CHECK (duration_ms >= 0),
    happened_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX ix_operation_log_time ON operation_log (happened_at DESC, id DESC);
COMMENT ON TABLE operation_log IS '接口操作记录；不保存请求正文、会话标识或返回值';
COMMENT ON COLUMN operation_log.id IS '操作记录主键；同一时间按此键倒序';
COMMENT ON COLUMN operation_log.request_id IS '服务端生成的请求追踪号，对应响应头 X-Request-Id';
COMMENT ON COLUMN operation_log.actor IS '经认证的账号；未认证使用 anonymous';
COMMENT ON COLUMN operation_log.operation_key IS '稳定的操作标识，业务动作来自注册表';
COMMENT ON COLUMN operation_log.http_status IS 'HTTP 响应状态码';
COMMENT ON COLUMN operation_log.duration_ms IS '请求处理耗时（毫秒），不含本表写入';
COMMENT ON COLUMN operation_log.happened_at IS '请求完成记录时间，带时区';
