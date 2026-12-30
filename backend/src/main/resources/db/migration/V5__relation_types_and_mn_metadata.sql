-- ============================================================================
-- V5: Full Relation Types Metadata (1:1, 1:N, N:1, M:N)
-- ============================================================================

ALTER TABLE meta_relations
    ADD COLUMN IF NOT EXISTS join_table VARCHAR(80),
    ADD COLUMN IF NOT EXISTS join_source_column VARCHAR(80),
    ADD COLUMN IF NOT EXISTS join_target_column VARCHAR(80),
    ADD COLUMN IF NOT EXISTS inverse_label VARCHAR(150);

ALTER TABLE meta_relations
    DROP CONSTRAINT IF EXISTS chk_meta_relations_type;

ALTER TABLE meta_relations
    ADD CONSTRAINT chk_meta_relations_type
    CHECK (relation_type IN ('ONE_TO_ONE', 'ONE_TO_MANY', 'MANY_TO_ONE', 'MANY_TO_MANY'));

-- ----------------------------------------------------------------------------
-- 1. Promote opportunity_source_lead to ONE_TO_ONE (1:1)
--    Each lead converts to at most one opportunity.
-- ----------------------------------------------------------------------------
UPDATE meta_relations
SET relation_type = 'ONE_TO_ONE',
    inverse_label = 'Výsledná příležitost'
WHERE name = 'opportunity_source_lead';

UPDATE meta_fields mf
SET unique_value = TRUE
FROM meta_entities me
WHERE mf.entity_id = me.id
  AND me.entity_name = 'opportunity'
  AND mf.field_name = 'source_lead_id';

INSERT INTO meta_validation_rules (entity_id, field_name, rule_type, rule_value, error_message, active)
SELECT me.id, 'source_lead_id', 'UNIQUE', NULL, 'Tento lead je již přiřazen k jiné příležitosti (vazba 1:1).', TRUE
FROM meta_entities me
WHERE me.entity_name = 'opportunity'
  AND NOT EXISTS (
      SELECT 1 FROM meta_validation_rules r
      WHERE r.entity_id = me.id AND r.field_name = 'source_lead_id' AND r.rule_type = 'UNIQUE'
  );

-- CREATE UNIQUE INDEX IF NOT EXISTS uq_opportunities_source_lead_id
--     ON opportunities(source_lead_id)
--     WHERE source_lead_id IS NOT NULL;

-- ----------------------------------------------------------------------------
-- 2. Register ONE_TO_MANY (1:N) relations explicitly in metadata
--    Convention: source_entity is the "1" side (source_column = 'id'),
--                target_entity is the "N" side (target_column = FK column).
-- ----------------------------------------------------------------------------
INSERT INTO meta_relations (name, source_entity_id, target_entity_id, relation_type, source_column, target_column, display_label, inverse_label, target_display_field, on_delete_action)
VALUES
('account_contacts',
 (SELECT id FROM meta_entities WHERE entity_name = 'account'),
 (SELECT id FROM meta_entities WHERE entity_name = 'contact'),
 'ONE_TO_MANY', 'id', 'account_id', 'Kontakty', 'Firma', 'full_name', 'SET NULL'),
('account_opportunities',
 (SELECT id FROM meta_entities WHERE entity_name = 'account'),
 (SELECT id FROM meta_entities WHERE entity_name = 'opportunity'),
 'ONE_TO_MANY', 'id', 'account_id', 'Příležitosti', 'Firma', 'name', 'SET NULL'),
('lead_activities',
 (SELECT id FROM meta_entities WHERE entity_name = 'lead'),
 (SELECT id FROM meta_entities WHERE entity_name = 'activity'),
 'ONE_TO_MANY', 'id', 'lead_id', 'Aktivity a úkoly', 'Lead', 'subject', 'CASCADE'),
('opportunity_activities',
 (SELECT id FROM meta_entities WHERE entity_name = 'opportunity'),
 (SELECT id FROM meta_entities WHERE entity_name = 'activity'),
 'ONE_TO_MANY', 'id', 'opportunity_id', 'Aktivity', 'Příležitost', 'subject', 'CASCADE'),
('account_activities',
 (SELECT id FROM meta_entities WHERE entity_name = 'account'),
 (SELECT id FROM meta_entities WHERE entity_name = 'activity'),
 'ONE_TO_MANY', 'id', 'account_id', 'Aktivity', 'Firma', 'subject', 'SET NULL')
ON CONFLICT (name) DO NOTHING;

-- ----------------------------------------------------------------------------
-- 3. Register crm_group entity so existing lead_groups table is a real
--    MANY_TO_MANY (M:N) relation in metadata.
-- ----------------------------------------------------------------------------
INSERT INTO meta_entities (entity_name, table_name, display_name, plural_name, description, module_code, icon, display_field, status, deployed, system_entity, current_version, created_by)
VALUES ('crm_group', 'crm_groups', 'Skupina', 'Skupiny', 'Skupiny uživatelů přiřaditelné k leadům (vazba M:N)', 'groups', 'users', 'name', 'PUBLISHED', TRUE, TRUE, 1, 'system')
ON CONFLICT (entity_name) DO NOTHING;

INSERT INTO meta_fields (entity_id, field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
SELECT id, f.field_name, f.column_name, f.display_name, f.data_type, f.length, f.nullable, f.unique_value, f.default_value, f.indexed, f.list_visible, f.form_visible, f.sort_order
FROM meta_entities, (VALUES
    ('name',        'name',        'Název skupiny', 'STRING', 150, FALSE, TRUE,  NULL, TRUE,  TRUE, TRUE, 10),
    ('description', 'description', 'Popis',         'TEXT',   NULL, TRUE, FALSE, NULL, FALSE, TRUE, TRUE, 20)
) AS f(field_name, column_name, display_name, data_type, length, nullable, unique_value, default_value, indexed, list_visible, form_visible, sort_order)
WHERE entity_name = 'crm_group'
ON CONFLICT (entity_id, field_name) DO NOTHING;

INSERT INTO meta_relations (
    name, source_entity_id, target_entity_id, relation_type,
    source_column, target_column, join_table, join_source_column, join_target_column,
    display_label, inverse_label, target_display_field, on_delete_action
)
VALUES (
    'lead_crm_groups',
    (SELECT id FROM meta_entities WHERE entity_name = 'lead'),
    (SELECT id FROM meta_entities WHERE entity_name = 'crm_group'),
    'MANY_TO_MANY',
    'id', 'id', 'lead_groups', 'lead_id', 'group_id',
    'Skupiny', 'Leady', 'name', 'CASCADE'
)
ON CONFLICT (name) DO NOTHING;
