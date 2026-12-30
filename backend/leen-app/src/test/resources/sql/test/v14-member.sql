SELECT COUNT(*) FROM staff_account a JOIN department d ON d.id = a.department_id
WHERE a.username = 'legacy.demo' AND a.role_key = 'factory' AND a.enabled = TRUE
  AND a.revision = 7 AND a.custom_access = FALSE AND a.edit_version = 1
  AND a.position_code IS NULL AND d.name = '历史生产部' AND d.parent_id IS NULL
