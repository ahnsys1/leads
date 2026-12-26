-- ============================================================================
-- V3: Internationalization (i18n) + Screen Customization (meta_screens)
-- ============================================================================

-- 1. Languages & Translation Catalog
CREATE TABLE app_languages (
    code            VARCHAR(16) PRIMARY KEY,
    name            VARCHAR(100) NOT NULL,
    native_name     VARCHAR(100) NOT NULL,
    is_default      BOOLEAN NOT NULL DEFAULT FALSE,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order      INT NOT NULL DEFAULT 100,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE meta_translations (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    language_code     VARCHAR(16) NOT NULL REFERENCES app_languages(code) ON DELETE CASCADE,
    translation_key   VARCHAR(200) NOT NULL,
    translation_value TEXT NOT NULL,
    category          VARCHAR(60) NOT NULL DEFAULT 'COMMON',
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_meta_translation UNIQUE (language_code, translation_key)
);

CREATE INDEX idx_meta_translations_lang ON meta_translations(language_code);
CREATE INDEX idx_meta_translations_cat ON meta_translations(category);

-- 2. Customizable Screen Definitions
CREATE TABLE meta_screens (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    screen_code     VARCHAR(100) NOT NULL UNIQUE,
    screen_type     VARCHAR(30) NOT NULL, -- DASHBOARD, PIPELINE, LIST, REPORTS, CUSTOM
    entity_name     VARCHAR(80),
    title           VARCHAR(200) NOT NULL,
    subtitle        VARCHAR(400),
    title_key       VARCHAR(200),
    subtitle_key    VARCHAR(200),
    config_json     JSONB NOT NULL DEFAULT '{}'::jsonb,
    status          VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
    current_version INT NOT NULL DEFAULT 1,
    created_by      VARCHAR(100),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_meta_screens_type ON meta_screens(screen_type);
CREATE INDEX idx_meta_screens_entity ON meta_screens(entity_name);

-- 3. New RBAC Modules for Screen Designer and Localization Admin
INSERT INTO app_modules (code, name, description, category, icon, route, entity_name, sort_order, system_module) VALUES
('screen_designer', 'Screen Designer',    'Kustomizace dashboardu, pipeline, seznamů a obrazovek', 'DESIGNER', 'sliders', '/designers/screens', NULL, 115, TRUE),
('i18n_admin',      'Lokalizace (i18n)',  'Správa jazyků a překladů aplikace',                     'ADMIN',    'globe',   '/admin/i18n',        NULL, 135, TRUE)
ON CONFLICT (code) DO NOTHING;

INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete)
SELECT r.id, m.id, TRUE, TRUE, TRUE, TRUE, TRUE
FROM app_roles r
JOIN app_modules m ON m.code IN ('screen_designer', 'i18n_admin')
WHERE r.code = 'ADMIN'
ON CONFLICT (role_id, module_id) DO NOTHING;

-- 4. Seed Default Languages (cs = default, en)
INSERT INTO app_languages (code, name, native_name, is_default, active, sort_order) VALUES
('cs', 'Czech',   'Čeština', TRUE,  TRUE, 10),
('en', 'English', 'English', FALSE, TRUE, 20)
ON CONFLICT (code) DO NOTHING;

-- 5. Seed Translations (CS)
INSERT INTO meta_translations (language_code, translation_key, translation_value, category) VALUES
('cs', 'app.title',               'Leads Platform',                       'COMMON'),
('cs', 'app.subtitle',            'Metadata CRM',                         'COMMON'),
('cs', 'common.save',             'Uložit',                               'COMMON'),
('cs', 'common.cancel',           'Zrušit',                               'COMMON'),
('cs', 'common.delete',           'Smazat',                               'COMMON'),
('cs', 'common.edit',             'Upravit',                              'COMMON'),
('cs', 'common.detail',           'Detail',                               'COMMON'),
('cs', 'common.search',           'Hledat…',                              'COMMON'),
('cs', 'common.search_btn',       'Hledat',                               'COMMON'),
('cs', 'common.refresh',          'Obnovit',                              'COMMON'),
('cs', 'common.logout',           'Odhlásit',                             'COMMON'),
('cs', 'common.language',         'Jazyk',                                'COMMON'),
('cs', 'common.yes',              'Ano',                                  'COMMON'),
('cs', 'common.no',               'Ne',                                   'COMMON'),
('cs', 'common.prev',             '← Předchozí',                          'COMMON'),
('cs', 'common.next',             'Další →',                              'COMMON'),
('cs', 'common.total_records',    'Celkem záznamů',                       'COMMON'),
('cs', 'common.page',             'Stránka',                              'COMMON'),
('cs', 'common.no_records',       'Žádné záznamy nenalezeny.',            'COMMON'),
('cs', 'common.actions',          'Akce',                                 'COMMON'),
('cs', 'common.new_record',       '+ Nový záznam',                        'COMMON'),
('cs', 'common.back_to_list',     '← Zpět na seznam',                     'COMMON'),
('cs', 'common.save_record',      'Uložit záznam',                        'COMMON'),
('cs', 'common.saving',           'Ukládám…',                             'COMMON'),
('cs', 'common.customize_screen', 'Upravit obrazovku',                    'COMMON'),

('cs', 'nav.cat.CRM',             'Obchod a CRM',                         'NAV'),
('cs', 'nav.cat.CUSTOM',          'Vlastní moduly',                       'NAV'),
('cs', 'nav.cat.ANALYTICS',       'Analytika',                            'NAV'),
('cs', 'nav.cat.DESIGNER',        'Designery (Metadata)',                 'NAV'),
('cs', 'nav.cat.ADMIN',           'Administrace',                         'NAV'),
('cs', 'nav.module.dashboard',         'Dashboard',                       'NAV'),
('cs', 'nav.module.pipeline',          'Pipeline (Kanban)',               'NAV'),
('cs', 'nav.module.leads',             'Leady',                           'NAV'),
('cs', 'nav.module.accounts',          'Firmy',                           'NAV'),
('cs', 'nav.module.contacts',          'Kontakty',                        'NAV'),
('cs', 'nav.module.opportunities',     'Příležitosti',                    'NAV'),
('cs', 'nav.module.activities',        'Aktivity a úkoly',                'NAV'),
('cs', 'nav.module.pipeline_stages',   'Fáze pipeline',                   'NAV'),
('cs', 'nav.module.reports',           'Reporty',                         'NAV'),
('cs', 'nav.module.schema_designer',   'Schema Designer',                 'NAV'),
('cs', 'nav.module.form_designer',     'Form Designer',                   'NAV'),
('cs', 'nav.module.workflow_designer', 'Workflow Designer',               'NAV'),
('cs', 'nav.module.screen_designer',   'Screen Designer',                 'NAV'),
('cs', 'nav.module.report_designer',   'Report Designer',                 'NAV'),
('cs', 'nav.module.rbac_admin',        'Role a oprávnění',                'NAV'),
('cs', 'nav.module.i18n_admin',        'Lokalizace (i18n)',               'NAV'),
('cs', 'nav.module.deployments',       'Verze a nasazení',                'NAV'),

('cs', 'login.subtitle',          'Rozšiřitelný metadata-driven CRM systém', 'LOGIN'),
('cs', 'login.username',          'Uživatelské jméno',                    'LOGIN'),
('cs', 'login.password',          'Heslo',                                'LOGIN'),
('cs', 'login.submit',            'Přihlásit se',                         'LOGIN'),
('cs', 'login.loading',           'Přihlašuji…',                          'LOGIN'),
('cs', 'login.demo_title',        'Demo účty',                            'LOGIN'),

('cs', 'dashboard.title',         'Dashboard',                            'DASHBOARD'),
('cs', 'dashboard.subtitle',      'Přehled obchodních příležitostí, leadů a posledních událostí.', 'DASHBOARD'),
('cs', 'dashboard.open_pipeline', 'Otevřít Pipeline',                     'DASHBOARD'),
('cs', 'dashboard.new_lead',      '+ Nový Lead',                          'DASHBOARD'),
('cs', 'dashboard.kpi_open_leads','Otevřené leady',                       'DASHBOARD'),
('cs', 'dashboard.kpi_pipeline',  'Aktivní pipeline',                     'DASHBOARD'),
('cs', 'dashboard.kpi_won',       'Vyhrané obchody',                      'DASHBOARD'),
('cs', 'dashboard.kpi_activities','Plánované aktivity',                   'DASHBOARD'),
('cs', 'dashboard.funnel_title',  'Pipeline podle fází',                  'DASHBOARD'),
('cs', 'dashboard.all_reports',   'Všechny reporty',                      'DASHBOARD'),
('cs', 'dashboard.audit_title',   'Poslední audit log',                   'DASHBOARD'),
('cs', 'dashboard.audit_user',    'Uživatel',                             'DASHBOARD'),
('cs', 'dashboard.audit_action',  'Akce',                                 'DASHBOARD'),
('cs', 'dashboard.audit_entity',  'Entita',                               'DASHBOARD'),
('cs', 'dashboard.audit_time',    'Čas',                                  'DASHBOARD'),
('cs', 'dashboard.no_events',     'Zatím žádné události.',                'DASHBOARD'),

('cs', 'pipeline.title',          'Pipeline (Kanban)',                    'PIPELINE'),
('cs', 'pipeline.subtitle',       'Přesun fáze automaticky spouští publikovaná workflow pravidla (ON_STAGE_CHANGE).', 'PIPELINE'),
('cs', 'pipeline.table_view',     'Tabulkový pohled',                     'PIPELINE'),
('cs', 'pipeline.new_opp',        '+ Nová příležitost',                   'PIPELINE'),
('cs', 'pipeline.empty_col',      'Žádné příležitosti',                   'PIPELINE'),

('cs', 'reports.title',           'Reporty',                              'REPORTS'),
('cs', 'reports.subtitle',        'Dynamicky generované reporty podle definic uložených v metadatech.', 'REPORTS'),
('cs', 'reports.designer_btn',    'Report Designer',                      'REPORTS'),
('cs', 'reports.no_data',         'Žádná data',                           'REPORTS'),

('cs', 'i18n.title',              'Lokalizace (i18n)',                    'I18N'),
('cs', 'i18n.subtitle',           'Spravujte jazyky a překladové klíče přímo v databázi bez nutnosti rebuildu.', 'I18N'),
('cs', 'screen_designer.title',   'Screen Designer',                      'DESIGNER'),
('cs', 'screen_designer.subtitle','Kustomizujte dashboard, pipeline, seznamy entit i reporty s verzováním a rollbackem.', 'DESIGNER')
ON CONFLICT (language_code, translation_key) DO NOTHING;

-- 6. Seed Translations (EN)
INSERT INTO meta_translations (language_code, translation_key, translation_value, category) VALUES
('en', 'app.title',               'Leads Platform',                       'COMMON'),
('en', 'app.subtitle',            'Metadata CRM',                         'COMMON'),
('en', 'common.save',             'Save',                                 'COMMON'),
('en', 'common.cancel',           'Cancel',                               'COMMON'),
('en', 'common.delete',           'Delete',                               'COMMON'),
('en', 'common.edit',             'Edit',                                 'COMMON'),
('en', 'common.detail',           'Detail',                               'COMMON'),
('en', 'common.search',           'Search…',                              'COMMON'),
('en', 'common.search_btn',       'Search',                               'COMMON'),
('en', 'common.refresh',          'Refresh',                              'COMMON'),
('en', 'common.logout',           'Sign out',                             'COMMON'),
('en', 'common.language',         'Language',                             'COMMON'),
('en', 'common.yes',              'Yes',                                  'COMMON'),
('en', 'common.no',               'No',                                   'COMMON'),
('en', 'common.prev',             '← Previous',                           'COMMON'),
('en', 'common.next',             'Next →',                               'COMMON'),
('en', 'common.total_records',    'Total records',                        'COMMON'),
('en', 'common.page',             'Page',                                 'COMMON'),
('en', 'common.no_records',       'No records found.',                    'COMMON'),
('en', 'common.actions',          'Actions',                              'COMMON'),
('en', 'common.new_record',       '+ New record',                         'COMMON'),
('en', 'common.back_to_list',     '← Back to list',                       'COMMON'),
('en', 'common.save_record',      'Save record',                          'COMMON'),
('en', 'common.saving',           'Saving…',                              'COMMON'),
('en', 'common.customize_screen', 'Customize screen',                     'COMMON'),

('en', 'nav.cat.CRM',             'Sales & CRM',                          'NAV'),
('en', 'nav.cat.CUSTOM',          'Custom Modules',                       'NAV'),
('en', 'nav.cat.ANALYTICS',       'Analytics',                            'NAV'),
('en', 'nav.cat.DESIGNER',        'Designers (Metadata)',                 'NAV'),
('en', 'nav.cat.ADMIN',           'Administration',                       'NAV'),
('en', 'nav.module.dashboard',         'Dashboard',                       'NAV'),
('en', 'nav.module.pipeline',          'Pipeline (Kanban)',               'NAV'),
('en', 'nav.module.leads',             'Leads',                           'NAV'),
('en', 'nav.module.accounts',          'Accounts',                        'NAV'),
('en', 'nav.module.contacts',          'Contacts',                        'NAV'),
('en', 'nav.module.opportunities',     'Opportunities',                   'NAV'),
('en', 'nav.module.activities',        'Activities & Tasks',              'NAV'),
('en', 'nav.module.pipeline_stages',   'Pipeline Stages',                 'NAV'),
('en', 'nav.module.reports',           'Reports',                         'NAV'),
('en', 'nav.module.schema_designer',   'Schema Designer',                 'NAV'),
('en', 'nav.module.form_designer',     'Form Designer',                   'NAV'),
('en', 'nav.module.workflow_designer', 'Workflow Designer',               'NAV'),
('en', 'nav.module.screen_designer',   'Screen Designer',                 'NAV'),
('en', 'nav.module.report_designer',   'Report Designer',                 'NAV'),
('en', 'nav.module.rbac_admin',        'Roles & Permissions',             'NAV'),
('en', 'nav.module.i18n_admin',        'Localization (i18n)',             'NAV'),
('en', 'nav.module.deployments',       'Versions & Deployments',          'NAV'),

('en', 'login.subtitle',          'Extensible metadata-driven CRM platform', 'LOGIN'),
('en', 'login.username',          'Username',                             'LOGIN'),
('en', 'login.password',          'Password',                             'LOGIN'),
('en', 'login.submit',            'Sign in',                              'LOGIN'),
('en', 'login.loading',           'Signing in…',                          'LOGIN'),
('en', 'login.demo_title',        'Demo accounts',                        'LOGIN'),

('en', 'dashboard.title',         'Dashboard',                            'DASHBOARD'),
('en', 'dashboard.subtitle',      'Overview of opportunities, leads and recent events.', 'DASHBOARD'),
('en', 'dashboard.open_pipeline', 'Open Pipeline',                        'DASHBOARD'),
('en', 'dashboard.new_lead',      '+ New Lead',                           'DASHBOARD'),
('en', 'dashboard.kpi_open_leads','Open leads',                           'DASHBOARD'),
('en', 'dashboard.kpi_pipeline',  'Active pipeline',                      'DASHBOARD'),
('en', 'dashboard.kpi_won',       'Won deals',                            'DASHBOARD'),
('en', 'dashboard.kpi_activities','Planned activities',                   'DASHBOARD'),
('en', 'dashboard.funnel_title',  'Pipeline by stage',                    'DASHBOARD'),
('en', 'dashboard.all_reports',   'All reports',                          'DASHBOARD'),
('en', 'dashboard.audit_title',   'Recent audit log',                     'DASHBOARD'),
('en', 'dashboard.audit_user',    'User',                                 'DASHBOARD'),
('en', 'dashboard.audit_action',  'Action',                               'DASHBOARD'),
('en', 'dashboard.audit_entity',  'Entity',                               'DASHBOARD'),
('en', 'dashboard.audit_time',    'Time',                                 'DASHBOARD'),
('en', 'dashboard.no_events',     'No events yet.',                       'DASHBOARD'),

('en', 'pipeline.title',          'Pipeline (Kanban)',                    'PIPELINE'),
('en', 'pipeline.subtitle',       'Moving a stage automatically triggers published workflows (ON_STAGE_CHANGE).', 'PIPELINE'),
('en', 'pipeline.table_view',     'Table view',                           'PIPELINE'),
('en', 'pipeline.new_opp',        '+ New opportunity',                    'PIPELINE'),
('en', 'pipeline.empty_col',      'No opportunities',                     'PIPELINE'),

('en', 'reports.title',           'Reports',                              'REPORTS'),
('en', 'reports.subtitle',        'Dynamically generated reports from metadata definitions.', 'REPORTS'),
('en', 'reports.designer_btn',    'Report Designer',                      'REPORTS'),
('en', 'reports.no_data',         'No data',                              'REPORTS'),

('en', 'i18n.title',              'Localization (i18n)',                  'I18N'),
('en', 'i18n.subtitle',           'Manage languages and translation keys directly in the database without rebuilding.', 'I18N'),
('en', 'screen_designer.title',   'Screen Designer',                      'DESIGNER'),
('en', 'screen_designer.subtitle','Customize dashboard, pipeline, entity lists and reports with versioning and rollback.', 'DESIGNER')
ON CONFLICT (language_code, translation_key) DO NOTHING;

-- 7. Seed Customizable Screen Definitions
INSERT INTO meta_screens (screen_code, screen_type, entity_name, title, subtitle, title_key, subtitle_key, config_json, status, current_version, created_by) VALUES
('dashboard', 'DASHBOARD', NULL, 'Dashboard', 'Přehled obchodních příležitostí, leadů a posledních událostí.',
 'dashboard.title', 'dashboard.subtitle',
 '{
   "widgets": [
     {"id": "kpi_open_leads", "type": "KPI", "titleKey": "dashboard.kpi_open_leads", "metricKey": "openLeads", "visible": true, "order": 10},
     {"id": "kpi_pipeline",   "type": "KPI", "titleKey": "dashboard.kpi_pipeline",   "metricKey": "pipelineValue", "visible": true, "order": 20},
     {"id": "kpi_won",        "type": "KPI", "titleKey": "dashboard.kpi_won",        "metricKey": "wonValue", "visible": true, "order": 30},
     {"id": "kpi_activities", "type": "KPI", "titleKey": "dashboard.kpi_activities", "metricKey": "plannedActivities", "visible": true, "order": 40},
     {"id": "funnel",         "type": "FUNNEL", "titleKey": "dashboard.funnel_title", "visible": true, "order": 50},
     {"id": "audit",          "type": "AUDIT",  "titleKey": "dashboard.audit_title",  "visible": true, "order": 60}
   ],
   "actions": [
     {"labelKey": "dashboard.open_pipeline", "route": "/pipeline", "variant": "default", "visible": true},
     {"labelKey": "dashboard.new_lead", "route": "/data/lead/new", "variant": "primary", "visible": true}
   ],
   "showKpiRow": true,
   "columns": 2
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('pipeline', 'PIPELINE', 'opportunity', 'Pipeline (Kanban)', 'Přesun fáze automaticky spouští publikovaná workflow pravidla (ON_STAGE_CHANGE).',
 'pipeline.title', 'pipeline.subtitle',
 '{
   "showStageSum": true,
   "showProbability": true,
   "showOwner": true,
   "showQuickMove": true,
   "showColorBorder": true,
   "cardMinWidth": 230,
   "showTableButton": true,
   "showNewButton": true
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('reports', 'REPORTS', NULL, 'Reporty', 'Dynamicky generované reporty podle definic uložených v metadatech.',
 'reports.title', 'reports.subtitle',
 '{
   "layoutColumns": 2,
   "showDescriptions": true,
   "showChartBadge": true,
   "hiddenReports": []
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('list_lead', 'LIST', 'lead', 'Leady', 'Správa poptávek a kvalifikace leadů', NULL, NULL,
 '{
   "columns": ["title", "company_name", "email", "phone", "source", "status", "score", "estimated_value"],
   "pageSize": 20,
   "defaultSortBy": "created_at",
   "defaultSortDir": "desc",
   "showSearch": true,
   "showNewButton": true,
   "showDeleteButton": true
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('list_opportunity', 'LIST', 'opportunity', 'Příležitosti', 'Obchodní příležitosti a nabídky', NULL, NULL,
 '{
   "columns": ["name", "amount", "currency", "stage_code", "probability", "expected_close", "owner_username"],
   "pageSize": 20,
   "defaultSortBy": "created_at",
   "defaultSortDir": "desc",
   "showSearch": true,
   "showNewButton": true,
   "showDeleteButton": true
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('list_account', 'LIST', 'account', 'Firmy', 'Evidence společností a zákazníků', NULL, NULL,
 '{
   "columns": ["name", "industry", "company_id_no", "phone", "city", "country", "owner_username"],
   "pageSize": 20,
   "defaultSortBy": "name",
   "defaultSortDir": "asc",
   "showSearch": true,
   "showNewButton": true,
   "showDeleteButton": true
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('list_contact', 'LIST', 'contact', 'Kontakty', 'Kontaktní osoby navázané na firmy', NULL, NULL,
 '{
   "columns": ["full_name", "email", "phone", "job_title", "owner_username", "gdpr_consent"],
   "pageSize": 20,
   "defaultSortBy": "full_name",
   "defaultSortDir": "asc",
   "showSearch": true,
   "showNewButton": true,
   "showDeleteButton": true
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('list_activity', 'LIST', 'activity', 'Aktivity a úkoly', 'Hovory, schůzky, e-maily a úkoly', NULL, NULL,
 '{
   "columns": ["subject", "activity_type", "status", "due_date", "owner_username"],
   "pageSize": 20,
   "defaultSortBy": "due_date",
   "defaultSortDir": "asc",
   "showSearch": true,
   "showNewButton": true,
   "showDeleteButton": true
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('list_pipeline_stage', 'LIST', 'pipeline_stage', 'Fáze pipeline', 'Číselník fází obchodního procesu', NULL, NULL,
 '{
   "columns": ["code", "name", "sort_order", "probability", "color", "is_won", "is_lost"],
   "pageSize": 20,
   "defaultSortBy": "sort_order",
   "defaultSortDir": "asc",
   "showSearch": false,
   "showNewButton": true,
   "showDeleteButton": true
 }'::jsonb, 'PUBLISHED', 1, 'system')
ON CONFLICT (screen_code) DO NOTHING;

-- 8. Initial v1 Version Snapshots for Screens
INSERT INTO meta_versions (artifact_type, artifact_key, version_number, status, change_summary, payload_json, created_by, published_at)
SELECT 'SCREEN', screen_code, 1, 'PUBLISHED', 'Výchozí systémová verze v1',
       jsonb_build_object(
         'screenCode', screen_code,
         'screenType', screen_type,
         'entityName', entity_name,
         'title', title,
         'subtitle', subtitle,
         'titleKey', title_key,
         'subtitleKey', subtitle_key,
         'config', config_json
       ),
       'system', NOW()
FROM meta_screens
ON CONFLICT (artifact_type, artifact_key, version_number) DO NOTHING;
