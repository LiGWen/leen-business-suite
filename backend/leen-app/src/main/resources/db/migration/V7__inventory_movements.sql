-- 实收、实发才改变在库。每张收料批、领料行、合格批或发货单只能产生一笔流水。
CREATE TABLE inventory_movement (
    source_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
    movement_type VARCHAR(16) NOT NULL,
    item_name VARCHAR(120) NOT NULL,
    units_delta INTEGER NOT NULL,
    operator_name VARCHAR(40),
    moved_at TIMESTAMP WITH TIME ZONE,
    CHECK ((movement_type IN ('RAW_IN','FINISHED_IN') AND units_delta > 0)
        OR (movement_type IN ('RAW_OUT','FINISHED_OUT') AND units_delta < 0))
);
CREATE INDEX inventory_item ON inventory_movement(item_name, movement_type);
CREATE INDEX inventory_recent ON inventory_movement(moved_at, source_id);

-- 领料的审计对象是工单，而非每一行分料。缺失历史事件时保留空时间与经办人，不冒用制单人。
INSERT INTO inventory_movement(source_id, movement_type, item_name, units_delta, operator_name, moved_at)
SELECT d.id,
       CASE d.kind WHEN 'raw' THEN 'RAW_IN' WHEN 'allocation' THEN 'RAW_OUT'
                   WHEN 'lot' THEN 'FINISHED_IN' ELSE 'FINISHED_OUT' END,
       d.title, CASE WHEN d.kind IN ('raw','lot') THEN d.qty ELSE -d.qty END,
       e.actor, e.happened_at
FROM document d LEFT JOIN event_log e ON e.id=(
    SELECT MIN(a.id) FROM event_log a
    WHERE a.record_id=CASE WHEN d.kind='allocation' THEN d.parent_id ELSE d.id END
      AND a.action=CASE d.kind WHEN 'raw' THEN 'receiveRaw' WHEN 'allocation' THEN 'issue'
                              WHEN 'lot' THEN 'receive' ELSE 'ship' END
)
WHERE (d.kind='raw' AND d.status='已收料') OR (d.kind='allocation' AND d.status='已领用')
   OR (d.kind='lot' AND d.status IN ('已入库','已发完')) OR d.kind='shipment';

-- 预留不是出库。排产校验和物料看板读取同一份余额，领用时预留消失并同时记负流水。
CREATE VIEW raw_balance AS
SELECT item_name, SUM(on_hand) AS on_hand, SUM(reserved) AS reserved,
       SUM(on_hand) - SUM(reserved) AS available
FROM (
    SELECT item_name, units_delta AS on_hand, 0 AS reserved
    FROM inventory_movement WHERE movement_type IN ('RAW_IN','RAW_OUT')
    UNION ALL
    SELECT title, 0, qty FROM document WHERE kind='allocation' AND status='已预留'
) changes_by_item
GROUP BY item_name;
