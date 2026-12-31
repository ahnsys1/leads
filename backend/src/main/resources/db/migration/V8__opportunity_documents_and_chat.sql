CREATE TABLE opportunity_documents (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    opportunity_id  UUID NOT NULL REFERENCES opportunities(id) ON DELETE CASCADE,
    file_name       VARCHAR(255) NOT NULL,
    content_type    VARCHAR(150) NOT NULL,
    file_extension  VARCHAR(16) NOT NULL,
    file_size       BIGINT NOT NULL,
    description     TEXT,
    file_data       BYTEA NOT NULL,
    uploaded_by     VARCHAR(100) NOT NULL,
    uploaded_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_opportunity_documents_opp_date
    ON opportunity_documents (opportunity_id, uploaded_at DESC);

CREATE TABLE opportunity_chat_messages (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    opportunity_id    UUID NOT NULL REFERENCES opportunities(id) ON DELETE CASCADE,
    author_username   VARCHAR(100) NOT NULL,
    author_full_name  VARCHAR(200) NOT NULL,
    message           TEXT NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_opportunity_chat_messages_opp_date
    ON opportunity_chat_messages (opportunity_id, created_at ASC);

CREATE TABLE opportunity_chat_reads (
    opportunity_id  UUID NOT NULL REFERENCES opportunities(id) ON DELETE CASCADE,
    username        VARCHAR(100) NOT NULL,
    last_read_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (opportunity_id, username)
);
