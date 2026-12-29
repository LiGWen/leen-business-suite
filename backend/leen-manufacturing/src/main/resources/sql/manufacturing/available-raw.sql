select coalesce(max(available),0) from raw_balance where item_name=?
