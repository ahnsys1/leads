CREATE TABLE discussions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title           VARCHAR(200) NOT NULL,
    lead_id         UUID REFERENCES leads(id) ON DELETE SET NULL,
    opportunity_id  UUID REFERENCES opportunities(id) ON DELETE SET NULL,
    created_by      VARCHAR(100) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_discussions_target CHECK (lead_id IS NOT NULL OR opportunity_id IS NOT NULL)
);

CREATE INDEX idx_discussions_lead_id ON discussions (lead_id);
CREATE INDEX idx_discussions_opportunity_id ON discussions (opportunity_id);
CREATE INDEX idx_discussions_updated_at ON discussions (updated_at DESC);

CREATE TABLE discussion_messages (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    discussion_id     UUID NOT NULL REFERENCES discussions(id) ON DELETE CASCADE,
    author_username   VARCHAR(100) NOT NULL,
    author_full_name  VARCHAR(200) NOT NULL,
    message           TEXT NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_discussion_messages_disc_date
    ON discussion_messages (discussion_id, created_at ASC);

CREATE TABLE discussion_reads (
    discussion_id  UUID NOT NULL REFERENCES discussions(id) ON DELETE CASCADE,
    username       VARCHAR(100) NOT NULL,
    last_read_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (discussion_id, username)
);

-- Migrate any existing single-thread opportunity chats into shared discussions
INSERT INTO discussions (title, lead_id, opportunity_id, created_by, created_at, updated_at)
SELECT 'Hlavní diskuze',
       o.source_lead_id,
       o.id,
       (SELECT m.author_username FROM opportunity_chat_messages m
        WHERE m.opportunity_id = o.id ORDER BY m.created_at ASC LIMIT 1),
       (SELECT MIN(m.created_at) FROM opportunity_chat_messages m WHERE m.opportunity_id = o.id),
       (SELECT MAX(m.created_at) FROM opportunity_chat_messages m WHERE m.opportunity_id = o.id)
FROM opportunities o
WHERE EXISTS (SELECT 1 FROM opportunity_chat_messages m WHERE m.opportunity_id = o.id);

INSERT INTO discussion_messages (discussion_id, author_username, author_full_name, message, created_at)
SELECT d.id, m.author_username, m.author_full_name, m.message, m.created_at
FROM opportunity_chat_messages m
JOIN discussions d ON d.opportunity_id = m.opportunity_id;

INSERT INTO discussion_reads (discussion_id, username, last_read_at)
SELECT d.id, r.username, r.last_read_at
FROM opportunity_chat_reads r
JOIN discussions d ON d.opportunity_id = r.opportunity_id
ON CONFLICT (discussion_id, username) DO UPDATE SET last_read_at = GREATEST(discussion_reads.last_read_at, EXCLUDED.last_read_at);
