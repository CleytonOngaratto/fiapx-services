-- username e VARCHAR(64) para casar com video.owner_id: o sub do JWT vira o owner_id dos videos
-- e o prefixo das chaves no S3, entao alargar aqui aceitaria username que nao cabe la.
CREATE TABLE app_user (
    id             UUID         PRIMARY KEY,
    username       VARCHAR(64)  NOT NULL,
    email          VARCHAR(255) NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL
);

CREATE UNIQUE INDEX idx_app_user_username ON app_user (username);
