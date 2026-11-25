CREATE TABLE users (
    id            BIGSERIAL    PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    quota_bytes   BIGINT       NOT NULL,
    used_bytes    BIGINT       NOT NULL DEFAULT 0,
    created_at    TIMESTAMP    NOT NULL,
    CONSTRAINT chk_users_used_nonneg CHECK (used_bytes >= 0)
);

CREATE TABLE storage_nodes (
    id             BIGSERIAL    PRIMARY KEY,
    address        VARCHAR(255) NOT NULL UNIQUE,
    capacity_bytes BIGINT       NOT NULL,
    used_bytes     BIGINT       NOT NULL DEFAULT 0,
    status         VARCHAR(20)  NOT NULL,
    last_heartbeat TIMESTAMP,
    created_at     TIMESTAMP    NOT NULL
);

CREATE TABLE files (
    id         BIGSERIAL    PRIMARY KEY,
    owner_id   BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name       VARCHAR(255) NOT NULL,
    size_bytes BIGINT       NOT NULL DEFAULT 0,
    sha256     VARCHAR(64),
    status     VARCHAR(20)  NOT NULL,
    created_at TIMESTAMP    NOT NULL
);
CREATE INDEX idx_files_owner ON files (owner_id);
CREATE INDEX idx_files_owner_name ON files (owner_id, lower(name));

CREATE TABLE chunks (
    id          BIGSERIAL   PRIMARY KEY,
    file_id     BIGINT      NOT NULL REFERENCES files (id) ON DELETE CASCADE,
    chunk_index INTEGER     NOT NULL,
    size_bytes  BIGINT      NOT NULL,
    sha256      VARCHAR(64) NOT NULL,
    CONSTRAINT uq_chunks_file_index UNIQUE (file_id, chunk_index)
);

CREATE TABLE chunk_replicas (
    id         BIGSERIAL   PRIMARY KEY,
    chunk_id   BIGINT      NOT NULL REFERENCES chunks (id) ON DELETE CASCADE,
    node_id    BIGINT      NOT NULL REFERENCES storage_nodes (id) ON DELETE CASCADE,
    status     VARCHAR(20) NOT NULL,
    created_at TIMESTAMP   NOT NULL,
    CONSTRAINT uq_replicas_chunk_node UNIQUE (chunk_id, node_id)
);
CREATE INDEX idx_replicas_node ON chunk_replicas (node_id);
