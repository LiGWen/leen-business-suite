select request_id, actor, operation_key, http_status, duration_ms, happened_at
from operation_log
where position(lower(?) in lower(operation_key)) > 0
   or position(lower(?) in lower(actor)) > 0
   or position(lower(?) in lower(request_id)) > 0
order by happened_at desc, id desc
limit ? offset ?
