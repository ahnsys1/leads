-- ============================================================================
-- V4: User Groups & M:N Relationships (app_users <-> crm_groups <-> leads)
-- ============================================================================

CREATE TABLE crm_groups (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(150) NOT NULL UNIQUE,
    description TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE group_members (
    group_id    UUID NOT NULL REFERENCES crm_groups(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    added_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (group_id, user_id)
);

CREATE TABLE lead_groups (
    lead_id     UUID NOT NULL REFERENCES leads(id) ON DELETE CASCADE,
    group_id    UUID NOT NULL REFERENCES crm_groups(id) ON DELETE CASCADE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (lead_id, group_id)
);

CREATE INDEX idx_group_members_user ON group_members(user_id);
CREATE INDEX idx_lead_groups_group ON lead_groups(group_id);

-- ----------------------------------------------------------------------------
-- Register module in RBAC & sidebar navigation
-- ----------------------------------------------------------------------------
INSERT INTO app_modules (code, name, description, category, icon, route, entity_name, sort_order, active, system_module)
VALUES ('groups', 'Skupiny', 'Správa skupin uživatelů a přiřazení k leadům (M:N)', 'CRM', 'users', '/groups', NULL, 35, TRUE, TRUE)
ON CONFLICT (code) DO NOTHING;

-- ADMIN & SALES_MANAGER: full access
INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete)
SELECT r.id, m.id, TRUE, TRUE, TRUE, TRUE, TRUE
FROM app_roles r
JOIN app_modules m ON m.code = 'groups'
WHERE r.code IN ('ADMIN', 'SALES_MANAGER')
ON CONFLICT (role_id, module_id) DO NOTHING;

-- SALES_REP & ANALYST: list & read access
INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete)
SELECT r.id, m.id, TRUE, TRUE, FALSE, FALSE, FALSE
FROM app_roles r
JOIN app_modules m ON m.code = 'groups'
WHERE r.code IN ('SALES_REP', 'ANALYST')
ON CONFLICT (role_id, module_id) DO NOTHING;

-- ----------------------------------------------------------------------------
-- Localization (i18n) keys
-- ----------------------------------------------------------------------------
INSERT INTO meta_translations (language_code, translation_key, translation_value, category) VALUES
('cs', 'nav.module.groups', 'Skupiny', 'NAV'),
('en', 'nav.module.groups', 'Groups',  'NAV')
ON CONFLICT (language_code, translation_key) DO NOTHING;
