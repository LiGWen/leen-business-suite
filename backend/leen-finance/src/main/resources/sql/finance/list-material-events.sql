select action, record_id from event_log
 where action in ('arrive','receiveRaw','issue','processing','closeOrder','collect','pay')
 order by id
