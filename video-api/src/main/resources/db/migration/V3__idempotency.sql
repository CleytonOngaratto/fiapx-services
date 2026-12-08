CREATE TABLE upload_request (
    id               UUID         PRIMARY KEY,
    owner_id         VARCHAR(64)  NOT NULL,
    idempotency_key  VARCHAR(128) NOT NULL,
    video_id         UUID         NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL
);

-- O indice unico, e nao a consulta do interactor, e o que impede dois videos para a mesma
-- chave: duas requisicoes simultaneas erram a consulta as duas e sao desempatadas aqui.
CREATE UNIQUE INDEX idx_upload_request_owner_key ON upload_request (owner_id, idempotency_key);
