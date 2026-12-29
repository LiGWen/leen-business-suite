insert into inventory_movement(source_id,movement_type,item_name,units_delta,operator_name,moved_at)
values(?,?,?,?,?,current_timestamp)
