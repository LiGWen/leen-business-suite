select exists(select 1 from staff_account where username=? and enabled=true and revision=?)
