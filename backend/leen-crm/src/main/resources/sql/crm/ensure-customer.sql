insert into crm_customer(account_owner,customer_name)
select ?,? where not exists (select 1 from crm_customer where account_owner=? and customer_name=?)
