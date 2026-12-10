-- Reference data
CREATE TABLE genres (
    id   smallint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug varchar(40) NOT NULL UNIQUE,
    name varchar(60) NOT NULL
);

CREATE TABLE platforms (
    id   smallint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug varchar(40) NOT NULL UNIQUE,
    name varchar(60) NOT NULL
);

CREATE TABLE tags (
    id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug varchar(80) NOT NULL UNIQUE,
    name varchar(80) NOT NULL
);

INSERT INTO genres (slug, name) VALUES
    ('mmorpg', 'MMORPG'), ('rpg', 'RPG'), ('action', 'Action'), ('adventure', 'Adventure'),
    ('strategy', 'Strategy'), ('simulation', 'Simulation'), ('survival', 'Survival'), ('shooter', 'Shooter'),
    ('platformer', 'Platformer'), ('puzzle', 'Puzzle'), ('roguelike', 'Roguelike'), ('sports', 'Sports'),
    ('racing', 'Racing'), ('fighting', 'Fighting'), ('horror', 'Horror'), ('sandbox', 'Sandbox'),
    ('card', 'Card'), ('visual-novel', 'Visual Novel');

INSERT INTO platforms (slug, name) VALUES
    ('pc', 'PC'), ('ps5', 'PlayStation 5'), ('ps4', 'PlayStation 4'), ('xbox-series', 'Xbox Series X|S'),
    ('xbox-one', 'Xbox One'), ('switch', 'Nintendo Switch'), ('ios', 'iOS'), ('android', 'Android'),
    ('macos', 'macOS'), ('linux', 'Linux');

-- Shared media (uploaded images)
CREATE TABLE media (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    storage_key  varchar(200) NOT NULL UNIQUE,
    content_type varchar(50)  NOT NULL,
    size_bytes   bigint       NOT NULL,
    width        integer,
    height       integer,
    uploader_id  bigint       REFERENCES users (id) ON DELETE SET NULL,
    created_at   timestamptz  NOT NULL DEFAULT now()
);

-- Games
CREATE TABLE games (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug            varchar(120) NOT NULL UNIQUE,
    name            varchar(200) NOT NULL,
    summary         varchar(500),
    description     text,
    developer_name  varchar(200) NOT NULL,
    publisher_name  varchar(200),
    release_date    date,
    is_mmorpg       boolean      NOT NULL DEFAULT false,
    cover_media_id  bigint       REFERENCES media (id) ON DELETE SET NULL,
    status          varchar(16)  NOT NULL DEFAULT 'DRAFT',
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_games_status CHECK (status IN ('DRAFT', 'PUBLISHED'))
);

CREATE INDEX ix_games_name_lower ON games (lower(name));
CREATE INDEX ix_games_status_release ON games (status, release_date DESC);

CREATE TABLE game_genres (
    game_id  bigint   NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    genre_id smallint NOT NULL REFERENCES genres (id) ON DELETE CASCADE,
    PRIMARY KEY (game_id, genre_id)
);
CREATE INDEX ix_game_genres_genre ON game_genres (genre_id);

CREATE TABLE game_platforms (
    game_id     bigint   NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    platform_id smallint NOT NULL REFERENCES platforms (id) ON DELETE CASCADE,
    PRIMARY KEY (game_id, platform_id)
);
CREATE INDEX ix_game_platforms_platform ON game_platforms (platform_id);

CREATE TABLE game_tags (
    game_id bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    tag_id  bigint NOT NULL REFERENCES tags (id) ON DELETE CASCADE,
    PRIMARY KEY (game_id, tag_id)
);
CREATE INDEX ix_game_tags_tag ON game_tags (tag_id);

CREATE TABLE game_patches (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id     bigint       NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    version     varchar(40)  NOT NULL,
    title       varchar(200),
    released_at date         NOT NULL,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ux_game_patches_game_version UNIQUE (game_id, version)
);
CREATE INDEX ix_game_patches_game_released ON game_patches (game_id, released_at DESC);

CREATE TABLE game_follows (
    user_id    bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    game_id    bigint      NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, game_id)
);
CREATE INDEX ix_game_follows_game ON game_follows (game_id);

CREATE TABLE game_requests (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    requester_id    bigint        REFERENCES users (id) ON DELETE SET NULL,
    name            varchar(200)  NOT NULL,
    links           text,
    note            varchar(1000),
    status          varchar(16)   NOT NULL DEFAULT 'PENDING',
    reviewer_id     bigint        REFERENCES users (id) ON DELETE SET NULL,
    review_note     varchar(500),
    created_game_id bigint        REFERENCES games (id) ON DELETE SET NULL,
    created_at      timestamptz   NOT NULL DEFAULT now(),
    reviewed_at     timestamptz,
    CONSTRAINT ck_game_requests_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);
CREATE INDEX ix_game_requests_status_created ON game_requests (status, created_at);
CREATE INDEX ix_game_requests_requester_created ON game_requests (requester_id, created_at DESC);
