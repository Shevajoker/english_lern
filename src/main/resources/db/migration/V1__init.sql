CREATE TABLE device (
    id          UUID PRIMARY KEY,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE player (
    id          UUID PRIMARY KEY,
    device_id   UUID NOT NULL REFERENCES device (id),
    nickname    VARCHAR(32) NOT NULL,
    token       VARCHAR(64) NOT NULL UNIQUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_player_device ON player (device_id);

CREATE TABLE word_list (
    id               UUID PRIMARY KEY,
    owner_player_id  UUID NOT NULL REFERENCES player (id),
    name             VARCHAR(64) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE word (
    id          UUID PRIMARY KEY,
    list_id     UUID NOT NULL REFERENCES word_list (id) ON DELETE CASCADE,
    en          VARCHAR(120) NOT NULL,
    hot_weight  INTEGER NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uq_word_list_en ON word (list_id, lower(en));

CREATE TABLE translation (
    id        UUID PRIMARY KEY,
    word_id   UUID NOT NULL REFERENCES word (id) ON DELETE CASCADE,
    ru        VARCHAR(255) NOT NULL
);

CREATE INDEX idx_translation_word ON translation (word_id);

CREATE TABLE game (
    id               UUID PRIMARY KEY,
    code             VARCHAR(6) NOT NULL UNIQUE,
    host_player_id   UUID NOT NULL REFERENCES player (id),
    list_id          UUID NOT NULL REFERENCES word_list (id),
    rounds           INTEGER NOT NULL,
    target_count     INTEGER NOT NULL,
    penalty_enabled  BOOLEAN NOT NULL DEFAULT TRUE,
    status           VARCHAR(16) NOT NULL DEFAULT 'WAITING'
        CHECK (status IN ('WAITING', 'PLAYING', 'FINISHED', 'CANCELLED')),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at       TIMESTAMPTZ NOT NULL
);

CREATE TABLE game_player (
    game_id    UUID NOT NULL REFERENCES game (id) ON DELETE CASCADE,
    player_id  UUID NOT NULL REFERENCES player (id),
    role       VARCHAR(16) NOT NULL,
    score      INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (game_id, player_id)
);

CREATE TABLE round (
    id                  UUID PRIMARY KEY,
    game_id             UUID NOT NULL REFERENCES game (id) ON DELETE CASCADE,
    "index"             INTEGER NOT NULL,
    word_id             UUID NOT NULL REFERENCES word (id),
    correct_target_id   BIGINT NOT NULL,
    targets_snapshot    JSONB NOT NULL,
    t_reveal            TIMESTAMPTZ,
    resolved_at         TIMESTAMPTZ,
    winner_player_id    UUID REFERENCES player (id),
    winner_eff_ms       INTEGER,
    CONSTRAINT uq_round_game_index UNIQUE (game_id, "index")
);

CREATE TABLE round_attempt (
    id                BIGSERIAL PRIMARY KEY,
    round_id          UUID NOT NULL REFERENCES round (id) ON DELETE CASCADE,
    player_id         UUID NOT NULL REFERENCES player (id),
    target_id         BIGINT NOT NULL,
    server_receive_at TIMESTAMPTZ NOT NULL,
    eff_ms            INTEGER,
    correct           BOOLEAN NOT NULL
);

CREATE INDEX idx_round_attempt_round ON round_attempt (round_id);

CREATE TABLE player_word_stat (
    player_id   UUID NOT NULL REFERENCES player (id),
    word_id     UUID NOT NULL REFERENCES word (id),
    errors      INTEGER NOT NULL DEFAULT 0,
    times_seen  INTEGER NOT NULL DEFAULT 0,
    last_seen   TIMESTAMPTZ,
    PRIMARY KEY (player_id, word_id)
);