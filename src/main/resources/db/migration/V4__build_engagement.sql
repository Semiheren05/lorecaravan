-- Character classes of a game (admin managed)
CREATE TABLE game_classes (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id    bigint      NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    slug       varchar(60) NOT NULL,
    name       varchar(80) NOT NULL,
    sort_order integer     NOT NULL DEFAULT 0,
    CONSTRAINT ux_game_classes_game_slug UNIQUE (game_id, slug)
);

-- MMORPG builds. patch_id / class_id use NO ACTION so that deleting a whole game (cascade) still works,
-- while deleting a patch or class that is in use fails.
CREATE TABLE builds (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id            bigint       NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    author_id          bigint       REFERENCES users (id) ON DELETE SET NULL,
    patch_id           bigint       NOT NULL REFERENCES game_patches (id),
    class_id           bigint       NOT NULL REFERENCES game_classes (id),
    title              varchar(120) NOT NULL,
    slug               varchar(140) NOT NULL,
    playstyle          varchar(8)   NOT NULL,
    summary            varchar(300),
    content            jsonb        NOT NULL DEFAULT '{}'::jsonb,
    description_md     text         NOT NULL DEFAULT '',
    score              integer      NOT NULL DEFAULT 0,
    marked_outdated    boolean      NOT NULL DEFAULT false,
    marked_outdated_by bigint       REFERENCES users (id) ON DELETE SET NULL,
    status             varchar(16)  NOT NULL DEFAULT 'PUBLISHED',
    created_at         timestamptz  NOT NULL DEFAULT now(),
    updated_at         timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_builds_playstyle CHECK (playstyle IN ('PVE', 'PVP', 'RAID')),
    CONSTRAINT ck_builds_status CHECK (status IN ('PUBLISHED', 'DELETED', 'HIDDEN')),
    CONSTRAINT ck_builds_description CHECK (char_length(description_md) <= 20000)
);
CREATE INDEX ix_builds_game_status_score ON builds (game_id, status, score DESC);
CREATE INDEX ix_builds_game_status_created ON builds (game_id, status, created_at DESC);
CREATE INDEX ix_builds_game_class ON builds (game_id, class_id);
CREATE INDEX ix_builds_game_patch ON builds (game_id, patch_id);
CREATE INDEX ix_builds_author ON builds (author_id);

CREATE TABLE recipes (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id        bigint       NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    author_id      bigint       REFERENCES users (id) ON DELETE SET NULL,
    patch_id       bigint       NOT NULL REFERENCES game_patches (id),
    item_name      varchar(120) NOT NULL,
    slug           varchar(140) NOT NULL,
    profession     varchar(60)  NOT NULL,
    required_level integer,
    ingredients    jsonb        NOT NULL DEFAULT '[]'::jsonb,
    steps_md       text         NOT NULL DEFAULT '',
    score          integer      NOT NULL DEFAULT 0,
    status         varchar(16)  NOT NULL DEFAULT 'PUBLISHED',
    created_at     timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_recipes_status CHECK (status IN ('PUBLISHED', 'DELETED', 'HIDDEN')),
    CONSTRAINT ck_recipes_level CHECK (required_level IS NULL OR required_level BETWEEN 0 AND 1000),
    CONSTRAINT ck_recipes_steps CHECK (char_length(steps_md) <= 10000)
);
CREATE INDEX ix_recipes_game_status_score ON recipes (game_id, status, score DESC);
CREATE INDEX ix_recipes_game_status_created ON recipes (game_id, status, created_at DESC);
CREATE INDEX ix_recipes_game_profession ON recipes (game_id, profession);
CREATE INDEX ix_recipes_game_patch ON recipes (game_id, patch_id);
CREATE INDEX ix_recipes_author ON recipes (author_id);

-- Engagement (polymorphic: target_type + target_id, no foreign key to the target table)
CREATE TABLE votes (
    user_id     bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    target_type varchar(32) NOT NULL,
    target_id   bigint      NOT NULL,
    value       smallint    NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, target_type, target_id),
    CONSTRAINT ck_votes_value CHECK (value IN (-1, 1))
);
CREATE INDEX ix_votes_target ON votes (target_type, target_id);

CREATE TABLE comments (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    target_type varchar(32) NOT NULL,
    target_id   bigint      NOT NULL,
    author_id   bigint      REFERENCES users (id) ON DELETE SET NULL,
    parent_id   bigint      REFERENCES comments (id) ON DELETE CASCADE,
    body        text        NOT NULL,
    status      varchar(16) NOT NULL DEFAULT 'VISIBLE',
    created_at  timestamptz NOT NULL DEFAULT now(),
    edited_at   timestamptz,
    CONSTRAINT ck_comments_status CHECK (status IN ('VISIBLE', 'DELETED', 'HIDDEN')),
    CONSTRAINT ck_comments_body CHECK (char_length(body) <= 5000)
);
CREATE INDEX ix_comments_target_created ON comments (target_type, target_id, created_at);
CREATE INDEX ix_comments_parent ON comments (parent_id);

CREATE TABLE favorites (
    user_id     bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    target_type varchar(32) NOT NULL,
    target_id   bigint      NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, target_type, target_id)
);
CREATE INDEX ix_favorites_user_created ON favorites (user_id, created_at DESC);
