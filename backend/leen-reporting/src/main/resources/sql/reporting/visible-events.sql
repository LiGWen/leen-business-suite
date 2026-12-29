select actor,action,record_id,happened_at from event_log where actor=? or ? order by id desc limit 100
