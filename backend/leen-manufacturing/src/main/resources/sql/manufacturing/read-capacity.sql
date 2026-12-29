select d.id,d.title,d.qty,max(r.end_day) as last_day from document d
left join reservation r on r.line_id=d.id where d.kind='line'
group by d.id,d.title,d.qty order by d.id
