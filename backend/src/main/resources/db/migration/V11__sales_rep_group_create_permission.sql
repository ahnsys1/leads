INSERT INTO app_role_module_permissions (
    role_id, module_id, can_list, can_read, can_create, can_update, can_delete
)
SELECT r.id, m.id, TRUE, TRUE, TRUE, FALSE, FALSE
FROM app_roles r
JOIN app_modules m ON m.code = 'groups'
WHERE r.code = 'SALES_REP'
ON CONFLICT (role_id, module_id) DO UPDATE
SET can_create = TRUE;
