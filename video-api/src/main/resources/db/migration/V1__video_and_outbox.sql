CREATE TABLE video (
    id               UUID         PRIMARY KEY,
    owner_id         VARCHAR(64)  NOT NULL,
    filename         VARCHAR(255) NOT NULL,
    content_type     VARCHAR(128) NOT NULL,
    source_key       VARCHAR(512) NOT NULL,
    status           VARCHAR(32)  NOT NULL,
    zip_key          VARCHAR(512),
    frame_count      INTEGER,
    zip_size_bytes   BIGINT,
    error_code       VARCHAR(64),
    error_message    VARCHAR(1024),
    attempts         INTEGER      NOT NULL DEFAULT 0,
    version          BIGINT       NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_video_owner_created ON video (owner_id, created_at DESC);

CREATE TABLE outbox_message (
    id            UUID         PRIMARY KEY,
    aggregate_id  UUID         NOT NULL,
    routing_key   VARCHAR(128) NOT NULL,
    payload       TEXT         NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    attempts      INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL,
    sent_at       TIMESTAMPTZ
);

CREATE INDEX idx_outbox_pending ON outbox_message (status, created_at);

CREATE TABLE inbox_message (
    message_id   VARCHAR(128) PRIMARY KEY,
    received_at  TIMESTAMPTZ  NOT NULL
);
