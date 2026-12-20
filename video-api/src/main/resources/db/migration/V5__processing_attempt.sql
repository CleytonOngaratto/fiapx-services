CREATE TABLE video_processing_attempt (
    id           UUID         PRIMARY KEY,
    video_id     UUID         NOT NULL,
    message_id   VARCHAR(128) NOT NULL,
    event        VARCHAR(16)  NOT NULL,
    error_code   VARCHAR(64),
    recorded_at  TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_video_processing_attempt_video
    ON video_processing_attempt (video_id, recorded_at);
