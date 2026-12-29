-- 新流水的时间统一由数据库生成，与原 INSERT 使用 CURRENT_TIMESTAMP 一致。
-- 只改默认值，不回填缺少历史收发事件的空时间。
ALTER TABLE inventory_movement ALTER COLUMN moved_at SET DEFAULT CURRENT_TIMESTAMP;
