select coalesce(sum(f.qty),0) from mes_work_order w
join document b on b.parent_id=w.document_id and b.kind='batch'
join document l on l.parent_id=b.id and l.kind='lot'
join document s on s.parent_id=l.id and s.kind='shipment'
join document f on f.parent_id=s.id and f.kind='freight' and f.status='已签收'
where w.order_id=?
