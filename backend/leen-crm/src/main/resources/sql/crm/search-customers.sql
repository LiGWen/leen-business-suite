select c.id,c.customer_name,c.account_owner,coalesce(p.total,0),coalesce(p.active,0),
       coalesce(f.contacts,0),coalesce(s.orders,0),coalesce(s.amount,0)
from crm_customer c
left join (select customer_id,count(*) total,sum(case when d.status='跟进中' then 1 else 0 end) active
           from crm_opportunity o join document d on d.id=o.document_id group by customer_id) p on p.customer_id=c.id
left join (select o.customer_id,count(*) contacts from crm_follow_up u
           join crm_opportunity o on o.document_id=u.opportunity_id group by o.customer_id) f on f.customer_id=c.id
left join (select customer_id,count(*) orders,sum(contract_amount) amount
           from sales_order group by customer_id) s on s.customer_id=c.id
where (? or c.account_owner=?) and position(lower(?) in lower(c.customer_name)) > 0
order by c.id desc limit ? offset ?
