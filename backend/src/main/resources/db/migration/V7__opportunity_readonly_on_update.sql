-- ============================================================================
-- V7: Read-only after creation (read_only_on_update) metadata flag
--     Lock Firma, Kontakt, Zdrojový lead and Vlastník on opportunity after creation.
-- ============================================================================

ALTER TABLE meta_fields
    ADD COLUMN IF NOT EXISTS read_only_on_update BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE meta_fields mf
SET read_only_on_update = TRUE
FROM meta_entities me
WHERE mf.entity_id = me.id
  AND me.entity_name = 'opportunity'
  AND mf.field_name IN ('account_id', 'contact_id', 'source_lead_id', 'owner_username');
