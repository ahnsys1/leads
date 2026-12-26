-- ============================================================================
-- V2: Physical CRM Tables + Full Metadata Seed (Entities, Relations,
--     Validations, Forms, Workflows, Reports, RBAC, Initial Versions & Data)
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Core CRM Physical Tables (all registered in meta_entities below)
-- ----------------------------------------------------------------------------
CREATE TABLE pipeline_stages (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(50) NOT NULL UNIQUE,
    name            VARCHAR(120) NOT NULL,
    sort_order      INT NOT NULL DEFAULT 10,
    probability     INT NOT NULL DEFAULT 10,
    color           VARCHAR(20) DEFAULT '#2563eb',
    is_won          BOOLEAN NOT NULL DEFAULT FALSE,
    is_lost         BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE accounts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(200) NOT NULL,
    industry        VARCHAR(120),
    company_id_no   VARCHAR(40),
    website         VARCHAR(255),
    phone           VARCHAR(50),
    city            VARCHAR(120),
    country         VARCHAR(80) DEFAULT 'CZ',
    owner_username  VARCHAR(100),
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_accounts_name ON accounts(name);

CREATE TABLE contacts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    first_name      VARCHAR(100) NOT NULL,
    last_name       VARCHAR(100) NOT NULL,
    full_name       VARCHAR(210) NOT NULL,
    email           VARCHAR(200),
    phone           VARCHAR(50),
    job_title       VARCHAR(120),
    account_id      UUID REFERENCES accounts(id) ON DELETE SET NULL,
    owner_username  VARCHAR(100),
    gdpr_consent    BOOLEAN NOT NULL DEFAULT FALSE,
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_contacts_account ON contacts(account_id);
CREATE INDEX idx_contacts_email ON contacts(email);

CREATE TABLE lead_types (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(80) NOT NULL UNIQUE
);
CREATE INDEX idx_lead_types_name ON lead_types(name);

CREATE TABLE leads (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lead_number     DECIMAL,
    lead_type_id    UUID REFERENCES lead_types(id) ON DELETE SET NULL,
    title           VARCHAR(200) NOT NULL,
    first_name      VARCHAR(100),
    last_name       VARCHAR(100),
    company_name    VARCHAR(200),
    email           VARCHAR(200),
    phone           VARCHAR(50),
    source          VARCHAR(50) NOT NULL DEFAULT 'WEB',
    status          VARCHAR(40) NOT NULL DEFAULT 'NEW',
    score           INT NOT NULL DEFAULT 10,
    estimated_value NUMERIC(14,2) DEFAULT 0,
    owner_username  VARCHAR(100),
    next_action     VARCHAR(255),
    next_action_at  DATE,
    converted       BOOLEAN NOT NULL DEFAULT FALSE,
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_leads_status ON leads(status);
CREATE INDEX idx_leads_owner ON leads(owner_username);
CREATE INDEX idx_leads_email ON leads(email);
CREATE INDEX idx_leads_lead_number ON leads(lead_number);
CREATE INDEX idx_leads_lead_type ON leads(lead_type_id);

CREATE TABLE opportunities (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(200) NOT NULL,
    amount          NUMERIC(14,2) NOT NULL DEFAULT 0,
    currency        VARCHAR(10) NOT NULL DEFAULT 'CZK',
    stage_code      VARCHAR(50) NOT NULL DEFAULT 'NEW',
    probability     INT NOT NULL DEFAULT 10,
    expected_close  DATE,
    account_id      UUID REFERENCES accounts(id) ON DELETE SET NULL,
    contact_id      UUID REFERENCES contacts(id) ON DELETE SET NULL,
    source_lead_id  UUID REFERENCES leads(id) ON DELETE SET NULL,
    owner_username  VARCHAR(100),
    lost_reason     VARCHAR(255),
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_opp_stage ON opportunities(stage_code);
CREATE INDEX idx_opp_account ON opportunities(account_id);
CREATE INDEX idx_opp_owner ON opportunities(owner_username);

CREATE TABLE activities (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    subject         VARCHAR(200) NOT NULL,
    activity_type   VARCHAR(40) NOT NULL DEFAULT 'CALL',
    status          VARCHAR(30) NOT NULL DEFAULT 'PLANNED',
    due_date        DATE,
    lead_id         UUID REFERENCES leads(id) ON DELETE CASCADE,
    opportunity_id  UUID REFERENCES opportunities(id) ON DELETE CASCADE,
    account_id      UUID REFERENCES accounts(id) ON DELETE SET NULL,
    owner_username  VARCHAR(100),
    description     TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_act_lead ON activities(lead_id);
CREATE INDEX idx_act_opp ON activities(opportunity_id);
CREATE INDEX idx_act_due ON activities(due_date);

-- ----------------------------------------------------------------------------
-- 2. RBAC Modules & Roles
-- ----------------------------------------------------------------------------
INSERT INTO app_modules (code, name, description, category, icon, route, entity_name, sort_order, system_module) VALUES
('dashboard',         'Dashboard',          'Přehled KPI, pipeline a reportů',                   'CRM',      'dashboard', '/dashboard',            NULL,            10, TRUE),
('pipeline',          'Pipeline (Kanban)',  'Vizuální správa obchodních příležitostí po fázích', 'CRM',      'kanban',    '/pipeline',             'opportunity',   20, TRUE),
('leads',             'Leady',              'Správa poptávek a kvalifikace leadů',               'CRM',      'target',    '/data/lead',            'lead',          30, TRUE),
('accounts',          'Firmy',              'Evidence společností a zákazníků',                  'CRM',      'building',  '/data/account',         'account',       40, TRUE),
('contacts',          'Kontakty',           'Kontaktní osoby navázané na firmy',                 'CRM',      'users',     '/data/contact',         'contact',       50, TRUE),
('opportunities',     'Příležitosti',       'Obchodní příležitosti a nabídky',                   'CRM',      'briefcase', '/data/opportunity',     'opportunity',   60, TRUE),
('activities',        'Aktivity a úkoly',   'Hovory, schůzky, e-maily a úkoly',                  'CRM',      'calendar',  '/data/activity',        'activity',      70, TRUE),
('pipeline_stages',   'Fáze pipeline',      'Číselník fází obchodního procesu',                  'CRM',      'list',      '/data/pipeline_stage',  'pipeline_stage',75, TRUE),
('lead_types',        'Typy leadů',         'Číselník typů leadů',                               'CRM',      'tag',       '/data/lead_type',       'lead_type',     76, TRUE),
('reports',           'Reporty',            'Metadata reporty a analytika prodeje',              'ANALYTICS','chart',     '/reports',              NULL,            80, TRUE),
('schema_designer',   'Schema Designer',    'Návrh databázových tabulek, polí, vazeb a validací','DESIGNER', 'database',  '/designers/schema',     NULL,            90, TRUE),
('form_designer',     'Form Designer',      'Návrh formulářů a obrazovek z metadat',             'DESIGNER', 'layout',    '/designers/forms',      NULL,            100, TRUE),
('workflow_designer', 'Workflow Designer',  'Návrh automatizačních pravidel a akcí',             'DESIGNER', 'git-branch','/designers/workflows',  NULL,            110, TRUE),
('report_designer',   'Report Designer',    'Návrh vlastních reportů a grafů',                   'DESIGNER', 'pie-chart', '/designers/reports',    NULL,            120, TRUE),
('rbac_admin',        'Role a oprávnění',   'Správa uživatelů, rolí, modulů a CRUD+LIST práv',   'ADMIN',    'shield',    '/admin/rbac',           NULL,            130, TRUE),
('deployments',       'Verze a nasazení',   'Verzování, rollback, export/import metadat',        'ADMIN',    'upload',    '/admin/deployments',    NULL,            140, TRUE);

INSERT INTO app_roles (code, name, description, system_role) VALUES
('ADMIN',         'Administrátor',    'Plný přístup ke všem modulům, designerům a RBAC', TRUE),
('SALES_MANAGER', 'Obchodní manažer', 'Správa CRM dat, pipeline, reportů a workflow',    TRUE),
('SALES_REP',     'Obchodník',        'Běžná práce s leady, firmami, kontakty a obchody',TRUE),
('ANALYST',       'Analytik',         'Pouze čtení CRM dat a prohlížení reportů',        FALSE);

-- Admin: full access everywhere
INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete)
SELECT r.id, m.id, TRUE, TRUE, TRUE, TRUE, TRUE
FROM app_roles r CROSS JOIN app_modules m
WHERE r.code = 'ADMIN';

-- Sales Manager: full CRM + reports + workflow designer read/write
INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete)
SELECT r.id, m.id,
       TRUE, TRUE,
       m.code NOT IN ('rbac_admin', 'deployments'),
       m.code NOT IN ('rbac_admin', 'deployments'),
       m.code IN ('leads', 'accounts', 'contacts', 'opportunities', 'activities')
FROM app_roles r CROSS JOIN app_modules m
WHERE r.code = 'SALES_MANAGER'
  AND m.code NOT IN ('rbac_admin', 'schema_designer', 'deployments');

-- Sales Rep: CRM CRUD (no delete on accounts/stages), view dashboard/reports
INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete)
SELECT r.id, m.id,
       TRUE, TRUE,
       m.code IN ('leads', 'accounts', 'contacts', 'opportunities', 'activities'),
       m.code IN ('leads', 'accounts', 'contacts', 'opportunities', 'activities'),
       m.code IN ('activities')
FROM app_roles r CROSS JOIN app_modules m
WHERE r.code = 'SALES_REP'
  AND m.category IN ('CRM', 'ANALYTICS');

-- Analyst: read-only on CRM + Analytics
INSERT INTO app_role_module_permissions (role_id, module_id, can_list, can_read, can_create, can_update, can_delete)
SELECT r.id, m.id, TRUE, TRUE, FALSE, FALSE, FALSE
FROM app_roles r CROSS JOIN app_modules m
WHERE r.code = 'ANALYST'
  AND m.category IN ('CRM', 'ANALYTICS');

-- ----------------------------------------------------------------------------
-- 3. Metadata: Entities
-- ----------------------------------------------------------------------------
INSERT INTO meta_entities (entity_name, table_name, display_name, plural_name, description, module_code, icon, display_field, status, deployed, system_entity, current_version, created_by) VALUES
('pipeline_stage', 'pipeline_stages', 'Fáze pipeline', 'Fáze pipeline', 'Fáze obchodní pipeline s pravděpodobností uzavření', 'pipeline_stages', 'list',      'name',      'PUBLISHED', TRUE, TRUE, 1, 'system'),
('lead_type',      'lead_types',      'Typ leadu',     'Typy leadů',    'Číselník typů leadů',                                'lead_types',      'tag',       'name',      'PUBLISHED', TRUE, TRUE, 1, 'system'),
('account',        'accounts',        'Firma',         'Firmy',         'Obchodní společnosti a zákazníci',                   'accounts',        'building',  'name',      'PUBLISHED', TRUE, TRUE, 1, 'system'),
('contact',        'contacts',        'Kontakt',       'Kontakty',      'Kontaktní osoby u firem',                            'contacts',        'users',     'full_name', 'PUBLISHED', TRUE, TRUE, 1, 'system'),
('lead',           'leads',           'Lead',          'Leady',         'Potenciální obchodní poptávky před kvalifikací',     'leads',           'target',    'title',     'PUBLISHED', TRUE, TRUE, 1, 'system'),
('opportunity',    'opportunities',   'Příležitost',   'Příležitosti',  'Kvalifikované obchodní příležitosti v pipeline',     'opportunities',   'briefcase', 'name',      'PUBLISHED', TRUE, TRUE, 1, 'system'),
('activity',       'activities',      'Aktivita',      'Aktivity',      'Hovory, e-maily, schůzky a úkoly',                   'activities',      'calendar',  'subject',   'PUBLISHED', TRUE, TRUE, 1, 'system');

-- ----------------------------------------------------------------------------
-- 4. Metadata: Fields
-- ----------------------------------------------------------------------------
-- pipeline_stage
INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
SELECT id, f.field_name, f.column_name, f.display_name, f.data_type, f.length, f.nullable, f.unique_value, f.default_value, f.indexed, f.list_visible, f.form_visible, f.sort_order
FROM meta_entities, (VALUES
    ('code',        'code',        'Kód fáze',         'STRING',  50,   FALSE, TRUE,  NULL,      TRUE,  TRUE,  TRUE, 10),
    ('name',        'name',        'Název fáze',       'STRING',  120,  FALSE, FALSE, NULL,      FALSE, TRUE,  TRUE, 20),
    ('sort_order',  'sort_order',  'Pořadí',           'INTEGER', NULL, FALSE, FALSE, '10',      FALSE, TRUE,  TRUE, 30),
    ('probability', 'probability', 'Pravděpodobnost %','INTEGER', NULL, FALSE, FALSE, '10',      FALSE, TRUE,  TRUE, 40),
    ('color',       'color',       'Barva (HEX)',      'STRING',  20,   TRUE,  FALSE, '#2563eb', FALSE, TRUE,  TRUE, 50),
    ('is_won',      'is_won',      'Vyhraná fáze',     'BOOLEAN', NULL, FALSE, FALSE, 'false',   FALSE, TRUE,  TRUE, 60),
    ('is_lost',     'is_lost',     'Ztracená fáze',    'BOOLEAN', NULL, FALSE, FALSE, 'false',   FALSE, TRUE,  TRUE, 70)
) AS f(field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
WHERE entity_name = 'pipeline_stage';

-- account
INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
SELECT id, f.field_name, f.column_name, f.display_name, f.data_type, f.length, f.nullable, f.unique_value, f.default_value, f.indexed, f.list_visible, f.form_visible, f.sort_order
FROM meta_entities, (VALUES
    ('name',           'name',           'Název firmy', 'STRING', 200, FALSE, FALSE, NULL, TRUE,  TRUE,  TRUE, 10),
    ('industry',       'industry',       'Obor',        'STRING', 120, TRUE,  FALSE, NULL, FALSE, TRUE,  TRUE, 20),
    ('company_id_no',  'company_id_no',  'IČO',         'STRING', 40,  TRUE,  FALSE, NULL, FALSE, TRUE,  TRUE, 30),
    ('website',        'website',        'Web',         'URL',    255, TRUE,  FALSE, NULL, FALSE, FALSE, TRUE, 40),
    ('phone',          'phone',          'Telefon',     'PHONE',  50,  TRUE,  FALSE, NULL, FALSE, TRUE,  TRUE, 50),
    ('city',           'city',           'Město',       'STRING', 120, TRUE,  FALSE, NULL, FALSE, TRUE,  TRUE, 60),
    ('country',        'country',        'Země',        'STRING', 80,  TRUE,  FALSE, 'CZ', FALSE, TRUE,  TRUE, 70),
    ('owner_username', 'owner_username', 'Vlastník',    'STRING', 100, TRUE,  FALSE, NULL, FALSE, TRUE,  TRUE, 80),
    ('notes',          'notes',          'Poznámky',    'TEXT',   NULL,TRUE,  FALSE, NULL, FALSE, FALSE, TRUE, 90)
) AS f(field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
WHERE entity_name = 'account';

-- contact
INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
SELECT id, f.field_name, f.column_name, f.display_name, f.data_type, f.length, f.nullable, f.unique_value, f.default_value, f.indexed, f.list_visible, f.form_visible, f.sort_order
FROM meta_entities, (VALUES
    ('first_name',     'first_name',     'Jméno',          'STRING',  100, FALSE, FALSE, NULL,    FALSE, TRUE,  TRUE, 10),
    ('last_name',      'last_name',      'Příjmení',       'STRING',  100, FALSE, FALSE, NULL,    FALSE, TRUE,  TRUE, 20),
    ('full_name',      'full_name',      'Celé jméno',     'STRING',  210, FALSE, FALSE, NULL,    FALSE, TRUE,  TRUE, 30),
    ('email',          'email',          'E-mail',         'EMAIL',   200, TRUE,  FALSE, NULL,    TRUE,  TRUE,  TRUE, 40),
    ('phone',          'phone',          'Telefon',        'PHONE',   50,  TRUE,  FALSE, NULL,    FALSE, TRUE,  TRUE, 50),
    ('job_title',      'job_title',      'Pozice',         'STRING',  120, TRUE,  FALSE, NULL,    FALSE, TRUE,  TRUE, 60),
    ('account_id',     'account_id',     'Firma',          'UUID_REF',NULL,TRUE,  FALSE, NULL,    TRUE,  TRUE,  TRUE, 70),
    ('owner_username', 'owner_username', 'Vlastník',       'STRING',  100, TRUE,  FALSE, NULL,    FALSE, TRUE,  TRUE, 80),
    ('gdpr_consent',   'gdpr_consent',   'Souhlas GDPR',   'BOOLEAN', NULL,FALSE, FALSE, 'false', FALSE, TRUE,  TRUE, 90),
    ('notes',          'notes',          'Poznámky',       'TEXT',    NULL,TRUE,  FALSE, NULL,    FALSE, FALSE, TRUE, 100)
) AS f(field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
WHERE entity_name = 'contact';

-- lead
INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, read_only, sort_order)
SELECT id, f.field_name, f.column_name, f.display_name, f.data_type, f.length, f.nullable, f.unique_value, f.default_value, f.enum_options::jsonb, f.indexed, f.list_visible, f.form_visible, f.read_only, f.sort_order
FROM meta_entities, (VALUES
    ('title',           'title',           'Název leadu',         'STRING',  200,  FALSE, FALSE, NULL,  NULL,                                                     FALSE, TRUE,  TRUE,  FALSE, 10),
    ('company_name',    'company_name',    'Název firmy',         'STRING',  200,  TRUE,  FALSE, NULL,  NULL,                                                     FALSE, TRUE,  TRUE,  FALSE, 20),
    ('first_name',      'first_name',      'Jméno kontaktu',      'STRING',  100,  TRUE,  FALSE, NULL,  NULL,                                                     FALSE, FALSE, TRUE,  FALSE, 30),
    ('last_name',       'last_name',       'Příjmení kontaktu',   'STRING',  100,  TRUE,  FALSE, NULL,  NULL,                                                     FALSE, FALSE, TRUE,  FALSE, 40),
    ('email',           'email',           'E-mail',              'EMAIL',   200,  TRUE,  FALSE, NULL,  NULL,                                                     TRUE,  TRUE,  TRUE,  FALSE, 50),
    ('phone',           'phone',           'Telefon',             'PHONE',   50,   TRUE,  FALSE, NULL,  NULL,                                                     FALSE, TRUE,  TRUE,  FALSE, 60),
    ('source',          'source',          'Zdroj',               'ENUM',    50,   FALSE, FALSE, 'WEB', '["WEB","EMAIL","PHONE","REFERRAL","EVENT","PARTNER"]',   FALSE, TRUE,  TRUE,  FALSE, 70),
    ('status',          'status',          'Stav',                'ENUM',    40,   FALSE, FALSE, 'NEW', '["NEW","CONTACTED","QUALIFIED","DISQUALIFIED","CONVERTED"]', TRUE, TRUE, TRUE, FALSE, 80),
    ('score',           'score',           'Skóre (0-100)',       'INTEGER', NULL, FALSE, FALSE, '10',  NULL,                                                     FALSE, TRUE,  TRUE,  FALSE, 90),
    ('estimated_value', 'estimated_value', 'Odhadovaná hodnota',  'DECIMAL', NULL, TRUE,  FALSE, '0',   NULL,                                                     FALSE, TRUE,  TRUE,  FALSE, 100),
    ('owner_username',  'owner_username',  'Vlastník',            'STRING',  100,  TRUE,  FALSE, NULL,  NULL,                                                     TRUE,  TRUE,  TRUE,  FALSE, 110),
    ('next_action',     'next_action',     'Další krok',          'STRING',  255,  TRUE,  FALSE, NULL,  NULL,                                                     FALSE, TRUE,  TRUE,  FALSE, 120),
    ('next_action_at',  'next_action_at',  'Termín dalšího kroku','DATE',    NULL, TRUE,  FALSE, NULL,  NULL,                                                     FALSE, TRUE,  TRUE,  FALSE, 130),
    ('converted',       'converted',       'Převedeno',           'BOOLEAN', NULL, FALSE, FALSE, 'false',NULL,                                                    FALSE, TRUE,  FALSE, TRUE,  140),
    ('notes',           'notes',           'Poznámky',            'TEXT',    NULL, TRUE,  FALSE, NULL,  NULL,                                                     FALSE, FALSE, TRUE,  FALSE, 150),
    ('lead_number',     'lead_number',     'Číslo leadu',         'DECIMAL', NULL, TRUE,  FALSE, NULL,  NULL,                                                     TRUE,  TRUE,  TRUE,  FALSE, 160),
    ('lead_type_id',    'lead_type_id',    'Typ leadu',           'UUID_REF',NULL, TRUE,  FALSE, NULL,  NULL,                                                     TRUE,  TRUE,  TRUE,  FALSE, 170)
) AS f(field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, read_only, sort_order)
WHERE entity_name = 'lead';

-- lead_type
INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
SELECT id, f.field_name, f.column_name, f.display_name, f.data_type, f.length, f.nullable, f.unique_value, f.default_value, f.indexed, f.list_visible, f.form_visible, f.sort_order
FROM meta_entities, (VALUES
    ('name', 'name', 'Název typu leadu', 'STRING', 80, FALSE, TRUE, NULL, TRUE, TRUE, TRUE, 10)
) AS f(field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
WHERE entity_name = 'lead_type';

-- opportunity
INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, sort_order)
SELECT id, f.field_name, f.column_name, f.display_name, f.data_type, f.length, f.nullable, f.unique_value, f.default_value, f.enum_options::jsonb, f.indexed, f.list_visible, f.form_visible, f.sort_order
FROM meta_entities, (VALUES
    ('name',           'name',           'Název příležitosti',   'STRING',  200, FALSE, FALSE, NULL,  NULL,                   FALSE, TRUE,  TRUE, 10),
    ('amount',         'amount',         'Hodnota obchodu',      'DECIMAL', NULL,FALSE, FALSE, '0',   NULL,                   FALSE, TRUE,  TRUE, 20),
    ('currency',       'currency',       'Měna',                 'ENUM',    10,  FALSE, FALSE, 'CZK', '["CZK","EUR","USD"]',  FALSE, TRUE,  TRUE, 30),
    ('stage_code',     'stage_code',     'Fáze pipeline',        'ENUM',    50,  FALSE, FALSE, 'NEW', '["NEW","QUALIFIED","PROPOSAL","NEGOTIATION","WON","LOST"]', TRUE, TRUE, TRUE, 40),
    ('probability',    'probability',    'Pravděpodobnost %',    'INTEGER', NULL,FALSE, FALSE, '10',  NULL,                   FALSE, TRUE,  TRUE, 50),
    ('expected_close', 'expected_close', 'Plánované uzavření',   'DATE',    NULL,TRUE,  FALSE, NULL,  NULL,                   FALSE, TRUE,  TRUE, 60),
    ('account_id',     'account_id',     'Firma',                'UUID_REF',NULL,TRUE,  FALSE, NULL,  NULL,                   TRUE,  TRUE,  TRUE, 70),
    ('contact_id',     'contact_id',     'Kontakt',              'UUID_REF',NULL,TRUE,  FALSE, NULL,  NULL,                   FALSE, TRUE,  TRUE, 80),
    ('source_lead_id', 'source_lead_id', 'Zdrojový lead',        'UUID_REF',NULL,TRUE,  FALSE, NULL,  NULL,                   FALSE, FALSE, TRUE, 90),
    ('owner_username', 'owner_username', 'Vlastník',             'STRING',  100, TRUE,  FALSE, NULL,  NULL,                   TRUE,  TRUE,  TRUE, 100),
    ('lost_reason',    'lost_reason',    'Důvod ztráty',         'STRING',  255, TRUE,  FALSE, NULL,  NULL,                   FALSE, FALSE, TRUE, 110),
    ('notes',          'notes',          'Poznámky',             'TEXT',    NULL,TRUE,  FALSE, NULL,  NULL,                   FALSE, FALSE, TRUE, 120)
) AS f(field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, sort_order)
WHERE entity_name = 'opportunity';

-- activity
INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, sort_order)
SELECT id, f.field_name, f.column_name, f.display_name, f.data_type, f.length, f.nullable, f.unique_value, f.default_value, f.enum_options::jsonb, f.indexed, f.list_visible, f.form_visible, f.sort_order
FROM meta_entities, (VALUES
    ('subject',        'subject',        'Předmět',          'STRING',  200, FALSE, FALSE, NULL,      NULL,                                   FALSE, TRUE,  TRUE, 10),
    ('activity_type',  'activity_type',  'Typ aktivity',     'ENUM',    40,  FALSE, FALSE, 'CALL',    '["CALL","EMAIL","MEETING","TASK","NOTE"]', FALSE, TRUE, TRUE, 20),
    ('status',         'status',         'Stav',             'ENUM',    30,  FALSE, FALSE, 'PLANNED', '["PLANNED","DONE","CANCELLED"]',       FALSE, TRUE,  TRUE, 30),
    ('due_date',       'due_date',       'Termín',           'DATE',    NULL,TRUE,  FALSE, NULL,      NULL,                                   TRUE,  TRUE,  TRUE, 40),
    ('lead_id',        'lead_id',        'Lead',             'UUID_REF',NULL,TRUE,  FALSE, NULL,      NULL,                                   TRUE,  TRUE,  TRUE, 50),
    ('opportunity_id', 'opportunity_id', 'Příležitost',      'UUID_REF',NULL,TRUE,  FALSE, NULL,      NULL,                                   TRUE,  TRUE,  TRUE, 60),
    ('account_id',     'account_id',     'Firma',            'UUID_REF',NULL,TRUE,  FALSE, NULL,      NULL,                                   FALSE, TRUE,  TRUE, 70),
    ('owner_username', 'owner_username', 'Vlastník',         'STRING',  100, TRUE,  FALSE, NULL,      NULL,                                   FALSE, TRUE,  TRUE, 80),
    ('description',    'description',    'Popis / výstup',   'TEXT',    NULL,TRUE,  FALSE, NULL,      NULL,                                   FALSE, FALSE, TRUE, 90)
) AS f(field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, enum_options, indexed, list_visible, form_visible, sort_order)
WHERE entity_name = 'activity';

-- ----------------------------------------------------------------------------
-- 5. Metadata: Relations
-- ----------------------------------------------------------------------------
INSERT INTO meta_relations (name, source_entity_id, target_entity_id, relation_type, source_column, target_column, display_label, target_display_field, on_delete_action)
VALUES
('contact_account',
 (SELECT id FROM meta_entities WHERE entity_name = 'contact'),
 (SELECT id FROM meta_entities WHERE entity_name = 'account'),
 'MANY_TO_ONE', 'account_id', 'id', 'Firma', 'name', 'SET NULL'),
('opportunity_account',
 (SELECT id FROM meta_entities WHERE entity_name = 'opportunity'),
 (SELECT id FROM meta_entities WHERE entity_name = 'account'),
 'MANY_TO_ONE', 'account_id', 'id', 'Firma', 'name', 'SET NULL'),
('opportunity_contact',
 (SELECT id FROM meta_entities WHERE entity_name = 'opportunity'),
 (SELECT id FROM meta_entities WHERE entity_name = 'contact'),
 'MANY_TO_ONE', 'contact_id', 'id', 'Kontakt', 'full_name', 'SET NULL'),
('opportunity_source_lead',
 (SELECT id FROM meta_entities WHERE entity_name = 'opportunity'),
 (SELECT id FROM meta_entities WHERE entity_name = 'lead'),
 'MANY_TO_ONE', 'source_lead_id', 'id', 'Zdrojový lead', 'title', 'SET NULL'),
('activity_lead',
 (SELECT id FROM meta_entities WHERE entity_name = 'activity'),
 (SELECT id FROM meta_entities WHERE entity_name = 'lead'),
 'MANY_TO_ONE', 'lead_id', 'id', 'Lead', 'title', 'CASCADE'),
('activity_opportunity',
 (SELECT id FROM meta_entities WHERE entity_name = 'activity'),
 (SELECT id FROM meta_entities WHERE entity_name = 'opportunity'),
 'MANY_TO_ONE', 'opportunity_id', 'id', 'Příležitost', 'name', 'CASCADE'),
('activity_account',
 (SELECT id FROM meta_entities WHERE entity_name = 'activity'),
 (SELECT id FROM meta_entities WHERE entity_name = 'account'),
 'MANY_TO_ONE', 'account_id', 'id', 'Firma', 'name', 'SET NULL'),
('lead_lead_type',
 (SELECT id FROM meta_entities WHERE entity_name = 'lead'),
 (SELECT id FROM meta_entities WHERE entity_name = 'lead_type'),
 'MANY_TO_ONE', 'lead_type_id', 'id', 'Typ leadu', 'name', 'SET NULL');

-- ----------------------------------------------------------------------------
-- 6. Metadata: Validation Rules (enforced on BOTH backend API and Angular UI)
-- ----------------------------------------------------------------------------
INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message)
SELECT id, r.field_name, r.rule_type, r.rule_value, r.error_message
FROM meta_entities, (VALUES
    ('lead', 'title',           'REQUIRED',   NULL,   'Název leadu je povinný.'),
    ('lead', 'title',           'MIN_LENGTH', '3',    'Název leadu musí mít alespoň 3 znaky.'),
    ('lead', 'title',           'MAX_LENGTH', '200',  'Název leadu může mít nejvýše 200 znaků.'),
    ('lead', 'email',           'EMAIL',      NULL,   'Zadejte platnou e-mailovou adresu.'),
    ('lead', 'score',           'MIN',        '0',    'Skóre nesmí být menší než 0.'),
    ('lead', 'score',           'MAX',        '100',  'Skóre nesmí být větší než 100.'),
    ('lead', 'estimated_value', 'MIN',        '0',    'Odhadovaná hodnota nesmí být záporná.'),
    ('account', 'name',         'REQUIRED',   NULL,   'Název firmy je povinný.'),
    ('account', 'name',         'MIN_LENGTH', '2',    'Název firmy musí mít alespoň 2 znaky.'),
    ('account', 'company_id_no','REGEX',      '^[0-9]{8}$', 'IČO musí obsahovat přesně 8 číslic.'),
    ('contact', 'first_name',   'REQUIRED',   NULL,   'Jméno kontaktu je povinné.'),
    ('contact', 'last_name',    'REQUIRED',   NULL,   'Příjmení kontaktu je povinné.'),
    ('contact', 'email',        'EMAIL',      NULL,   'Zadejte platnou e-mailovou adresu.'),
    ('opportunity', 'name',        'REQUIRED', NULL,  'Název příležitosti je povinný.'),
    ('opportunity', 'amount',      'MIN',      '0',   'Hodnota obchodu nesmí být záporná.'),
    ('opportunity', 'probability', 'MIN',      '0',   'Pravděpodobnost musí být v rozsahu 0–100 %.'),
    ('opportunity', 'probability', 'MAX',      '100', 'Pravděpodobnost musí být v rozsahu 0–100 %.'),
    ('activity', 'subject',        'REQUIRED', NULL,  'Předmět aktivity je povinný.'),
    ('activity', 'subject',        'MIN_LENGTH','3',  'Předmět musí mít alespoň 3 znaky.'),
    ('pipeline_stage', 'code',     'REQUIRED', NULL,  'Kód fáze je povinný.'),
    ('pipeline_stage', 'name',     'REQUIRED', NULL,  'Název fáze je povinný.'),
    ('pipeline_stage', 'probability', 'MIN',   '0',   'Pravděpodobnost nesmí být menší než 0.'),
    ('pipeline_stage', 'probability', 'MAX',   '100', 'Pravděpodobnost nesmí být větší než 100.'),
    ('lead_type', 'name',             'REQUIRED', NULL, 'Název typu leadu je povinný.'),
    ('lead_type', 'name',             'UNIQUE',   NULL, 'Tento typ leadu již existuje.')
) AS r(ent, field_name, rule_type, rule_value, error_message)
WHERE meta_entities.entity_name = r.ent;

-- ----------------------------------------------------------------------------
-- 7. Default UI Forms (editable via Form Designer + versioned)
-- ----------------------------------------------------------------------------
INSERT INTO meta_forms (form_code, entity_name, name, description, is_default, layout_json, status, current_version, created_by) VALUES
('lead_default', 'lead', 'Výchozí formulář leadu', 'Sestavený formulář pro zakládání a kvalifikaci leadů', TRUE,
 '{
   "columns": 2,
   "sections": [
     {"title": "Základní údaje", "columns": 2, "fields": ["title", "company_name", "first_name", "last_name", "email", "phone"]},
     {"title": "Kvalifikace a obchodní potenciál", "columns": 2, "fields": ["source", "status", "score", "estimated_value", "owner_username"]},
     {"title": "Další krok a poznámky", "columns": 2, "fields": ["next_action", "next_action_at", "notes"]}
   ],
   "relatedTabs": [
     {"entityName": "activity", "relationField": "lead_id", "label": "Aktivity a úkoly"}
   ]
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('opportunity_default', 'opportunity', 'Výchozí formulář příležitosti', 'Formulář obchodní příležitosti s napojením na firmu a kontakt', TRUE,
 '{
   "columns": 2,
   "sections": [
     {"title": "Obchodní příležitost", "columns": 2, "fields": ["name", "stage_code", "amount", "currency", "probability", "expected_close"]},
     {"title": "Vazby", "columns": 2, "fields": ["account_id", "contact_id", "source_lead_id", "owner_username"]},
     {"title": "Uzavření a poznámky", "columns": 1, "fields": ["lost_reason", "notes"]}
   ],
   "relatedTabs": [
     {"entityName": "activity", "relationField": "opportunity_id", "label": "Aktivity"}
   ]
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('account_default', 'account', 'Výchozí formulář firmy', 'Základní profil společnosti', TRUE,
 '{
   "columns": 2,
   "sections": [
     {"title": "Identifikace firmy", "columns": 2, "fields": ["name", "industry", "company_id_no", "website"]},
     {"title": "Kontakt a lokalita", "columns": 2, "fields": ["phone", "city", "country", "owner_username"]},
     {"title": "Poznámky", "columns": 1, "fields": ["notes"]}
   ],
   "relatedTabs": [
     {"entityName": "contact", "relationField": "account_id", "label": "Kontakty"},
     {"entityName": "opportunity", "relationField": "account_id", "label": "Příležitosti"},
     {"entityName": "activity", "relationField": "account_id", "label": "Aktivity"}
   ]
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('contact_default', 'contact', 'Výchozí formulář kontaktu', 'Karta kontaktní osoby', TRUE,
 '{
   "columns": 2,
   "sections": [
     {"title": "Osoba", "columns": 2, "fields": ["first_name", "last_name", "full_name", "job_title"]},
     {"title": "Komunikace a vazba", "columns": 2, "fields": ["email", "phone", "account_id", "owner_username", "gdpr_consent"]},
     {"title": "Poznámky", "columns": 1, "fields": ["notes"]}
   ]
 }'::jsonb, 'PUBLISHED', 1, 'system'),

('activity_default', 'activity', 'Výchozí formulář aktivity', 'Záznam aktivity / úkolu', TRUE,
 '{
   "columns": 2,
   "sections": [
     {"title": "Aktivita", "columns": 2, "fields": ["subject", "activity_type", "status", "due_date", "owner_username"]},
     {"title": "Vazby", "columns": 2, "fields": ["lead_id", "opportunity_id", "account_id"]},
     {"title": "Popis", "columns": 1, "fields": ["description"]}
   ]
 }'::jsonb, 'PUBLISHED', 1, 'system');

-- ----------------------------------------------------------------------------
-- 8. Default Workflows (stored in DB, editable via Workflow Designer)
-- ----------------------------------------------------------------------------
INSERT INTO meta_workflows (workflow_code, name, description, entity_name, trigger_event, conditions_json, actions_json, active, status, current_version, created_by) VALUES
('wf_new_lead_followup', 'Automatický úkol pro nový lead',
 'Po vytvoření nového leadu nastaví výchozí další krok a založí navazující úkol pro obchodníka.',
 'lead', 'ON_CREATE',
 '[{"field":"status","operator":"EQUALS","value":"NEW"}]'::jsonb,
 '[
   {"type":"CREATE_ACTIVITY","subject":"Úvodní kontakt: {{title}}","activityType":"CALL","status":"PLANNED","daysOffset":1}
 ]'::jsonb,
 TRUE, 'PUBLISHED', 1, 'system'),

('wf_high_score_lead', 'Vysoké skóre leadu → Kvalifikován',
 'Pokud má lead skóre >= 80 a je ve stavu NEW, označí jej jako QUALIFIED.',
 'lead', 'ON_UPDATE',
 '[{"field":"score","operator":"GTE","value":"80"},{"field":"status","operator":"EQUALS","value":"NEW"}]'::jsonb,
 '[
   {"type":"SET_FIELD","field":"status","value":"QUALIFIED"}
 ]'::jsonb,
 TRUE, 'PUBLISHED', 1, 'system'),

('wf_opp_stage_probability', 'Aktualizace pravděpodobnosti při změně fáze',
 'Při přesunu příležitosti do fáze PROPOSAL nastaví pravděpodobnost na 50 %.',
 'opportunity', 'ON_STAGE_CHANGE',
 '[{"field":"stage_code","operator":"EQUALS","value":"PROPOSAL"}]'::jsonb,
 '[
   {"type":"SET_FIELD","field":"probability","value":"50"},
   {"type":"CREATE_ACTIVITY","subject":"Follow-up po zaslání nabídky: {{name}}","activityType":"EMAIL","status":"PLANNED","daysOffset":3}
 ]'::jsonb,
 TRUE, 'PUBLISHED', 1, 'system');

-- ----------------------------------------------------------------------------
-- 9. Default Reports (stored in DB, editable via Report Designer)
-- ----------------------------------------------------------------------------
INSERT INTO meta_reports (report_code, name, description, entity_name, chart_type, group_by_field, metric_type, metric_field, filters_json, status, current_version, created_by) VALUES
('rep_leads_by_status', 'Leady podle stavu', 'Rozložení leadů podle aktuálního stavu', 'lead', 'BAR', 'status', 'COUNT', NULL, '[]'::jsonb, 'PUBLISHED', 1, 'system'),
('rep_leads_by_source', 'Leady podle zdroje', 'Z jakých kanálů přichází nejvíce poptávek', 'lead', 'PIE', 'source', 'COUNT', NULL, '[]'::jsonb, 'PUBLISHED', 1, 'system'),
('rep_opp_value_by_stage', 'Hodnota pipeline podle fází', 'Součet hodnoty obchodních příležitostí v jednotlivých fázích', 'opportunity', 'BAR', 'stage_code', 'SUM', 'amount', '[]'::jsonb, 'PUBLISHED', 1, 'system'),
('rep_opp_count_by_owner', 'Příležitosti podle obchodníka', 'Počet aktivních obchodů na obchodníka', 'opportunity', 'BAR', 'owner_username', 'COUNT', NULL, '[]'::jsonb, 'PUBLISHED', 1, 'system');

-- ----------------------------------------------------------------------------
-- 10. Sample CRM Data
-- ----------------------------------------------------------------------------
INSERT INTO pipeline_stages (code, name, sort_order, probability, color, is_won, is_lost) VALUES
('NEW',         'Nová příležitost', 10,  10,  '#64748b', FALSE, FALSE),
('QUALIFIED',   'Kvalifikováno',    20,  25,  '#2563eb', FALSE, FALSE),
('PROPOSAL',    'Nabídka odeslána', 30,  50,  '#7c3aed', FALSE, FALSE),
('NEGOTIATION', 'Vyjednávání',      40,  75,  '#d97706', FALSE, FALSE),
('WON',         'Vyhráno',          50,  100, '#16a34a', TRUE,  FALSE),
('LOST',        'Ztraceno',         60,  0,   '#dc2626', FALSE, TRUE);

INSERT INTO accounts (id, name, industry, company_id_no, website, phone, city, country, owner_username, notes) VALUES
('11111111-1111-1111-1111-111111111101', 'Moravia Tech s.r.o.',   'Výroba a automatizace', '28123456', 'https://moraviatech.example.cz', '+420 596 111 222', 'Ostrava', 'CZ', 'sales',   'Klíčový výrobní partner'),
('11111111-1111-1111-1111-111111111102', 'Nordic Logistics a.s.', 'Logistika',             '27456789', 'https://nordiclog.example.cz',   '+420 222 333 444', 'Praha',   'CZ', 'manager', 'Poptává digitalizaci skladu'),
('11111111-1111-1111-1111-111111111103', 'Alpine Retail CZ',      'Maloobchod',            '29988776', 'https://alpineretail.example.cz','+420 542 555 666', 'Brno',    'CZ', 'sales',   'Síť 18 prodejen');

INSERT INTO contacts (id, first_name, last_name, full_name, email, phone, job_title, account_id, owner_username, gdpr_consent) VALUES
('22222222-2222-2222-2222-222222222201', 'Petr',  'Novotný',   'Petr Novotný',   'novotny@moraviatech.example.cz', '+420 602 100 200', 'IT ředitel',         '11111111-1111-1111-1111-111111111101', 'sales',   TRUE),
('22222222-2222-2222-2222-222222222202', 'Eva',   'Králová',   'Eva Králová',    'kralova@nordiclog.example.cz',   '+420 603 200 300', 'Provozní ředitelka', '11111111-1111-1111-1111-111111111102', 'manager', TRUE),
('22222222-2222-2222-2222-222222222203', 'Tomáš', 'Dvořák',    'Tomáš Dvořák',   'dvorak@alpineretail.example.cz', '+420 604 300 400', 'Obchodní ředitel',   '11111111-1111-1111-1111-111111111103', 'sales',   TRUE);

INSERT INTO leads (id, title, first_name, last_name, company_name, email, phone, source, status, score, estimated_value, owner_username, next_action, next_action_at, converted, notes) VALUES
('33333333-3333-3333-3333-333333333301', 'Implementace CRM pro obchodní tým', 'Jan',    'Svoboda', 'Delta Engineering s.r.o.', 'svoboda@deltaeng.example.cz', '+420 777 111 222', 'WEB',      'NEW',       65, 350000, 'sales',   'Úvodní kvalifikační hovor', CURRENT_DATE + 1, FALSE, 'Poptávka z kontaktního formuláře'),
('33333333-3333-3333-3333-333333333302', 'Napojení e-shopu na sklad',         'Lucie',  'Benešová','GreenHome s.r.o.',         'benesova@greenhome.example.cz','+420 777 333 444','REFERRAL', 'QUALIFIED', 85, 520000, 'manager', 'Připravit demo prezentaci', CURRENT_DATE + 2, FALSE, 'Doporučení od existujícího klienta'),
('33333333-3333-3333-3333-333333333303', 'Automatizace fakturace a reportingu','Martin','Černý',   'Kovex Ostrava a.s.',       'cerny@kovex.example.cz',      '+420 777 555 666', 'EVENT',    'CONTACTED', 50, 240000, 'sales',   'Zaslat případovou studii',  CURRENT_DATE + 3, FALSE, 'Kontakt z konference Průmysl 4.0'),
('33333333-3333-3333-3333-333333333304', 'Klientský portál pro servis',        'Klára',  'Veselá',  'SolarPoint s.r.o.',        'vesela@solarpoint.example.cz','+420 777 888 999', 'EMAIL',    'NEW',       40, 180000, 'sales',   'Ověřit rozpočet a harmonogram', CURRENT_DATE + 4, FALSE, 'Zatím průzkum trhu');

INSERT INTO opportunities (id, name, amount, currency, stage_code, probability, expected_close, account_id, contact_id, owner_username, notes) VALUES
('44444444-4444-4444-4444-444444444401', 'Moravia Tech – Rozšíření ERP modulů',   680000, 'CZK', 'PROPOSAL',    50, CURRENT_DATE + 21, '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'sales',   'Nabídka odeslána minulý týden'),
('44444444-4444-4444-4444-444444444402', 'Nordic Logistics – WMS integrace',      920000, 'CZK', 'NEGOTIATION', 75, CURRENT_DATE + 14, '11111111-1111-1111-1111-111111111102', '22222222-2222-2222-2222-222222222202', 'manager', 'Finální ladění SLA podmínek'),
('44444444-4444-4444-4444-444444444403', 'Alpine Retail – Omnichannel CRM',       450000, 'CZK', 'QUALIFIED',   25, CURRENT_DATE + 45, '11111111-1111-1111-1111-111111111103', '22222222-2222-2222-2222-222222222203', 'sales',   'Probíhá technický workshop'),
('44444444-4444-4444-4444-444444444404', 'Moravia Tech – Podpora a školení 2027', 210000, 'CZK', 'WON',        100, CURRENT_DATE - 5,  '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'sales',   'Smlouva podepsána');

INSERT INTO activities (subject, activity_type, status, due_date, lead_id, opportunity_id, account_id, owner_username, description) VALUES
('Kvalifikační hovor – Delta Engineering', 'CALL',    'PLANNED', CURRENT_DATE + 1, '33333333-3333-3333-3333-333333333301', NULL,                                   NULL,                                   'sales',   'Zjistit počet uživatelů a integrace'),
('Demo prezentace – GreenHome',            'MEETING', 'PLANNED', CURRENT_DATE + 2, '33333333-3333-3333-3333-333333333302', NULL,                                   NULL,                                   'manager', 'Ukázat workflow a reporty'),
('Vyjednání SLA – Nordic Logistics',       'MEETING', 'PLANNED', CURRENT_DATE + 3, NULL,                                   '44444444-4444-4444-4444-444444444402', '11111111-1111-1111-1111-111111111102', 'manager', 'Potvrdit reakční časy'),
('Follow-up nabídky – Moravia Tech',       'EMAIL',   'DONE',    CURRENT_DATE - 1, NULL,                                   '44444444-4444-4444-4444-444444444401', '11111111-1111-1111-1111-111111111101', 'sales',   'Klient potvrdil přijetí nabídky');

-- ----------------------------------------------------------------------------
-- 11. Initial v1 Version Snapshots for Forms, Workflows, Reports
-- ----------------------------------------------------------------------------
INSERT INTO meta_versions (artifact_type, artifact_key, version_number, status, change_summary, payload_json, created_by, published_at)
SELECT 'FORM', form_code, 1, 'PUBLISHED', 'Výchozí systémová verze v1',
       jsonb_build_object('formCode', form_code, 'entityName', entity_name, 'name', name, 'description', description, 'isDefault', is_default, 'layoutJson', layout_json),
       'system', NOW()
FROM meta_forms;

INSERT INTO meta_versions (artifact_type, artifact_key, version_number, status, change_summary, payload_json, created_by, published_at)
SELECT 'WORKFLOW', workflow_code, 1, 'PUBLISHED', 'Výchozí systémová verze v1',
       jsonb_build_object('workflowCode', workflow_code, 'name', name, 'description', description, 'entityName', entity_name, 'triggerEvent', trigger_event, 'conditionsJson', conditions_json, 'actionsJson', actions_json, 'active', active),
       'system', NOW()
FROM meta_workflows;

INSERT INTO meta_versions (artifact_type, artifact_key, version_number, status, change_summary, payload_json, created_by, published_at)
SELECT 'REPORT', report_code, 1, 'PUBLISHED', 'Výchozí systémová verze v1',
       jsonb_build_object('reportCode', report_code, 'name', name, 'description', description, 'entityName', entity_name, 'chartType', chart_type, 'groupByField', group_by_field, 'metricType', metric_type, 'metricField', metric_field, 'filtersJson', filters_json),
       'system', NOW()
FROM meta_reports;

INSERT INTO meta_deployments (deployment_code, environment, deployment_type, status, summary, log_text, executed_by)
VALUES ('DEP-INIT-001', 'LOCAL', 'DDL_SYNC', 'SUCCESS',
        'Inicializace základního CRM schématu a metadat v1',
        'Created tables: pipeline_stages, accounts, contacts, leads, opportunities, activities; seeded RBAC, metadata, forms, workflows, reports.',
        'system');
