select source_id,movement_type,item_name,units_delta,operator_name,moved_at from inventory_movement
where position(lower(?) in lower(item_name)) > 0
order by moved_at desc nulls last, source_id desc limit ? offset ?
