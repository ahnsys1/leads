CREATE TABLE opportunity_groups (
    opportunity_id  UUID NOT NULL REFERENCES opportunities(id) ON DELETE CASCADE,
    group_id        UUID NOT NULL REFERENCES crm_groups(id) ON DELETE CASCADE,
    assigned_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (opportunity_id, group_id)
);

CREATE INDEX idx_opportunity_groups_group_id ON opportunity_groups (group_id);

-- Backfill existing converted opportunities with their source lead's groups
INSERT INTO opportunity_groups (opportunity_id, group_id)
SELECT o.id, lg.group_id
FROM opportunities o
JOIN lead_groups lg ON lg.lead_id = o.source_lead_id
ON CONFLICT DO NOTHING;
