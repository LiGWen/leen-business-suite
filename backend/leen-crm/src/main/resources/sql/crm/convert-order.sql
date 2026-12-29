insert into sales_order(document_id,opportunity_id,customer_id,contract_name,product_name,units,contract_amount)
select ?, p.document_id, p.customer_id, c.customer_name, p.product_name, p.units, p.quoted_amount
from crm_opportunity p join crm_customer c on c.id=p.customer_id where p.document_id=?
