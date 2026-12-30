INSERT INTO staff_account(username, password_hash, role_key, department_id, revision)
SELECT 'legacy.demo', 'not-a-credential', 'factory', id, 7 FROM department WHERE name = '历史生产部'
