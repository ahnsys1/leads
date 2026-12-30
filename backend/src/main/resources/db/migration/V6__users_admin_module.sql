-- ============================================================================
-- V6: Users Administration Module (RBAC & Sidebar Navigation)
-- ============================================================================

INSERT INTO app_modules (code, name, description, category, icon, route, entity_name, sort_order, active, system_module)
VALUES ('users_admin', 'Uživatelé', 'Správa uživatelských účtů, hesel, aktivace a přiřazení rolí', 'ADMIN', 'users', '/admin/users', NULL, 128, TRUE, TRUE)
ON CONFLICT (code) DO NOTHING;

INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete)
SELECT r.id, m.id, TRUE, TRUE, TRUE, TRUE, TRUE
FROM app_roles r
JOIN app_modules m ON m.code = 'users_admin'
WHERE r.code = 'ADMIN'
ON CONFLICT (role_id, module_id) DO NOTHING;

INSERT INTO meta_translations (language_code, translation_key, translation_value, category) VALUES
('cs', 'nav.module.users_admin', 'Uživatelé', 'NAV'),
('en', 'nav.module.users_admin', 'Users',     'NAV')
ON CONFLICT (language_code, translation_key) DO NOTHING;
