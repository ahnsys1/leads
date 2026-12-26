-- ============================================================================
-- V1: Core Platform Schema (RBAC, Metadata Engine, Versioning, Deployments)
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ----------------------------------------------------------------------------
-- 1. RBAC: Users, Roles, Modules, Permissions
-- ----------------------------------------------------------------------------
CREATE TABLE app_users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username        VARCHAR(100) NOT NULL UNIQUE,
    email           VARCHAR(200) NOT NULL UNIQUE,
    full_name       VARCHAR(200) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE app_roles (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(80) NOT NULL UNIQUE,
    name            VARCHAR(150) NOT NULL,
    description     TEXT,
    system_role     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE app_modules (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(80) NOT NULL UNIQUE,
    name            VARCHAR(150) NOT NULL,
    description     TEXT,
    category        VARCHAR(60) NOT NULL DEFAULT 'CRM',
    icon            VARCHAR(60) DEFAULT 'layers',
    route           VARCHAR(200),
    entity_name     VARCHAR(80),
    sort_order      INT NOT NULL DEFAULT 100,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    system_module   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE app_user_roles (
    user_id         UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    role_id         UUID NOT NULL REFERENCES app_roles(id) ON DELETE CASCADE,
    assigned_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE app_role_module_permissions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    role_id         UUID NOT NULL REFERENCES app_roles(id) ON DELETE CASCADE,
    module_id       UUID NOT NULL REFERENCES app_modules(id) ON DELETE CASCADE,
    can_list        BOOLEAN NOT NULL DEFAULT FALSE,
    can_read        BOOLEAN NOT NULL DEFAULT FALSE,
    can_create      BOOLEAN NOT NULL DEFAULT FALSE,
    can_update      BOOLEAN NOT NULL DEFAULT FALSE,
    can_delete      BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_role_module UNIQUE (role_id, module_id)
);

CREATE INDEX idx_rmp_role ON app_role_module_permissions(role_id);
CREATE INDEX idx_rmp_module ON app_role_module_permissions(module_id);

-- ----------------------------------------------------------------------------
-- 2. Metadata Engine: Entities (Tables), Fields (Columns), Relations, Rules
-- ----------------------------------------------------------------------------
CREATE TABLE meta_entities (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_name     VARCHAR(80) NOT NULL UNIQUE,
    table_name      VARCHAR(80) NOT NULL UNIQUE,
    display_name    VARCHAR(150) NOT NULL,
    plural_name     VARCHAR(150) NOT NULL,
    description     TEXT,
    module_code     VARCHAR(80),
    icon            VARCHAR(60) DEFAULT 'table',
    display_field   VARCHAR(80) NOT NULL DEFAULT 'name',
    status          VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
    deployed        BOOLEAN NOT NULL DEFAULT FALSE,
    system_entity   BOOLEAN NOT NULL DEFAULT FALSE,
    current_version INT NOT NULL DEFAULT 1,
    created_by      VARCHAR(100),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE meta_fields (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_id       UUID NOT NULL REFERENCES meta_entities(id) ON DELETE CASCADE,
    field_name      VARCHAR(80) NOT NULL,
    column_name     VARCHAR(80) NOT NULL,
    display_name    VARCHAR(150) NOT NULL,
    data_type       VARCHAR(40) NOT NULL,
    -- Supported: STRING, TEXT, INTEGER, DECIMAL, BOOLEAN, DATE, DATETIME, EMAIL, PHONE, URL, ENUM, UUID_REF
    length          INT,
    nullable        BOOLEAN NOT NULL DEFAULT TRUE,
    unique_value    BOOLEAN NOT NULL DEFAULT FALSE,
    default_value   TEXT,
    enum_options    JSONB,
    indexed         BOOLEAN NOT NULL DEFAULT FALSE,
    list_visible    BOOLEAN NOT NULL DEFAULT TRUE,
    form_visible    BOOLEAN NOT NULL DEFAULT TRUE,
    read_only       BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order      INT NOT NULL DEFAULT 100,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_meta_field UNIQUE (entity_id, field_name)
);

CREATE INDEX idx_meta_fields_entity ON meta_fields(entity_id);

CREATE TABLE meta_relations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                VARCHAR(120) NOT NULL UNIQUE,
    source_entity_id    UUID NOT NULL REFERENCES meta_entities(id) ON DELETE CASCADE,
    target_entity_id    UUID NOT NULL REFERENCES meta_entities(id) ON DELETE CASCADE,
    relation_type       VARCHAR(20) NOT NULL, -- MANY_TO_ONE, ONE_TO_MANY, ONE_TO_ONE
    source_column       VARCHAR(80) NOT NULL,
    target_column       VARCHAR(80) NOT NULL DEFAULT 'id',
    display_label       VARCHAR(150) NOT NULL,
    target_display_field VARCHAR(80) NOT NULL DEFAULT 'name',
    on_delete_action    VARCHAR(20) NOT NULL DEFAULT 'SET NULL',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_meta_rel_source ON meta_relations(source_entity_id);
CREATE INDEX idx_meta_rel_target ON meta_relations(target_entity_id);

CREATE TABLE meta_validation_rules (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_id       UUID NOT NULL REFERENCES meta_entities(id) ON DELETE CASCADE,
    field_name      VARCHAR(80) NOT NULL,
    rule_type       VARCHAR(40) NOT NULL,
    -- Supported: REQUIRED, MIN_LENGTH, MAX_LENGTH, MIN, MAX, REGEX, EMAIL, UNIQUE, ENUM
    rule_value      TEXT,
    error_message   VARCHAR(300) NOT NULL,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_meta_val_entity ON meta_validation_rules(entity_id);

-- ----------------------------------------------------------------------------
-- 3. UI Form Designer Metadata
-- ----------------------------------------------------------------------------
CREATE TABLE meta_forms (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    form_code       VARCHAR(100) NOT NULL UNIQUE,
    entity_name     VARCHAR(80) NOT NULL,
    name            VARCHAR(150) NOT NULL,
    description     TEXT,
    is_default      BOOLEAN NOT NULL DEFAULT FALSE,
    layout_json     JSONB NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
    current_version INT NOT NULL DEFAULT 1,
    created_by      VARCHAR(100),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 4. Workflow Engine Metadata & Executions
-- ----------------------------------------------------------------------------
CREATE TABLE meta_workflows (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_code   VARCHAR(100) NOT NULL UNIQUE,
    name            VARCHAR(150) NOT NULL,
    description     TEXT,
    entity_name     VARCHAR(80) NOT NULL,
    trigger_event   VARCHAR(40) NOT NULL,
    -- ON_CREATE, ON_UPDATE, ON_DELETE, ON_STAGE_CHANGE, ON_CONVERT
    conditions_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    actions_json    JSONB NOT NULL DEFAULT '[]'::jsonb,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    status          VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
    current_version INT NOT NULL DEFAULT 1,
    created_by      VARCHAR(100),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE workflow_executions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_id     UUID REFERENCES meta_workflows(id) ON DELETE SET NULL,
    workflow_code   VARCHAR(100) NOT NULL,
    entity_name     VARCHAR(80) NOT NULL,
    record_id       VARCHAR(80),
    trigger_event   VARCHAR(40) NOT NULL,
    status          VARCHAR(20) NOT NULL, -- SUCCESS, SKIPPED, FAILED
    message         TEXT,
    details_json    JSONB,
    executed_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_wf_exec_time ON workflow_executions(executed_at DESC);

-- ----------------------------------------------------------------------------
-- 5. Metadata-Driven Reports
-- ----------------------------------------------------------------------------
CREATE TABLE meta_reports (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    report_code     VARCHAR(100) NOT NULL UNIQUE,
    name            VARCHAR(150) NOT NULL,
    description     TEXT,
    entity_name     VARCHAR(80) NOT NULL,
    chart_type      VARCHAR(30) NOT NULL DEFAULT 'BAR', -- BAR, PIE, KPI, TABLE
    group_by_field  VARCHAR(80),
    metric_type     VARCHAR(20) NOT NULL DEFAULT 'COUNT', -- COUNT, SUM, AVG
    metric_field    VARCHAR(80),
    filters_json    JSONB NOT NULL DEFAULT '[]'::jsonb,
    status          VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
    current_version INT NOT NULL DEFAULT 1,
    created_by      VARCHAR(100),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 6. Universal Versioning & Metadata Deployments
-- ----------------------------------------------------------------------------
CREATE TABLE meta_versions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    artifact_type   VARCHAR(40) NOT NULL,
    -- ENTITY, FORM, WORKFLOW, REPORT, RBAC, BUNDLE
    artifact_key    VARCHAR(150) NOT NULL,
    version_number  INT NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    -- DRAFT, PUBLISHED, ARCHIVED, ROLLED_BACK
    change_summary  VARCHAR(500),
    payload_json    JSONB NOT NULL,
    created_by      VARCHAR(100),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at    TIMESTAMPTZ,
    CONSTRAINT uq_meta_version UNIQUE (artifact_type, artifact_key, version_number)
);

CREATE INDEX idx_meta_versions_lookup ON meta_versions(artifact_type, artifact_key, version_number DESC);

CREATE TABLE meta_deployments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    deployment_code VARCHAR(100) NOT NULL UNIQUE,
    environment     VARCHAR(40) NOT NULL DEFAULT 'LOCAL',
    deployment_type VARCHAR(40) NOT NULL, -- DDL_SYNC, BUNDLE_IMPORT, VERSION_PUBLISH, ROLLBACK
    status          VARCHAR(20) NOT NULL, -- SUCCESS, FAILED
    summary         VARCHAR(500),
    log_text        TEXT,
    bundle_json     JSONB,
    executed_by     VARCHAR(100),
    executed_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE app_audit_log (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username        VARCHAR(100),
    action          VARCHAR(60) NOT NULL,
    entity_name     VARCHAR(80),
    record_id       VARCHAR(80),
    details_json    JSONB,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_created_at ON app_audit_log(created_at DESC);
