select coalesce(sum(units_delta),0) from inventory_movement where movement_type in ('FINISHED_IN','FINISHED_OUT')
