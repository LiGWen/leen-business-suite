select a.username,a.password_hash,a.role_key,d.name,a.enabled,a.revision
  from staff_account a join department d on d.id=a.department_id
 where a.username=?
