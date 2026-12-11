-- Wiki: pages per game, their revisions (every edit is a revision) and categories.
-- wiki_pages and wiki_revisions reference each other, so the current_revision_id foreign key is added afterwards.
CREATE TABLE wiki_pages (
    id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id             bigint       NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    slug                varchar(140) NOT NULL,
    title               varchar(160) NOT NULL,
    current_revision_id bigint,
    locked              boolean      NOT NULL DEFAULT false,
    status              varchar(16)  NOT NULL DEFAULT 'PENDING',
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_wiki_pages_status CHECK (status IN ('PENDING', 'PUBLISHED', 'DELETED'))
);
-- A deleted page keeps its row and history; the same slug can be created again as a new page.
CREATE UNIQUE INDEX ux_wiki_pages_game_slug_live ON wiki_pages (game_id, slug) WHERE status <> 'DELETED';
CREATE INDEX ix_wiki_pages_game_status_title ON wiki_pages (game_id, status, lower(title));

CREATE TABLE wiki_revisions (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    page_id          bigint       NOT NULL REFERENCES wiki_pages (id) ON DELETE CASCADE,
    author_id        bigint       REFERENCES users (id) ON DELETE SET NULL,
    base_revision_id bigint       REFERENCES wiki_revisions (id) ON DELETE SET NULL,
    title            varchar(160) NOT NULL,
    content_md       text         NOT NULL,
    summary          varchar(200),
    status           varchar(16)  NOT NULL DEFAULT 'PENDING',
    -- incremented whenever the author replaces a pending revision; a review decision names the version it saw
    version          integer      NOT NULL DEFAULT 0,
    reviewer_id     bigint       REFERENCES users (id) ON DELETE SET NULL,
    review_note      varchar(500),
    reject_reason    varchar(32),
    created_at       timestamptz  NOT NULL DEFAULT now(),
    reviewed_at      timestamptz,
    CONSTRAINT ck_wiki_revisions_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_wiki_revisions_reason CHECK (reject_reason IS NULL
        OR reject_reason IN ('COPIED_CONTENT', 'LOW_QUALITY', 'VANDALISM', 'OTHER')),
    CONSTRAINT ck_wiki_revisions_content CHECK (char_length(content_md) <= 100000)
);
CREATE INDEX ix_wiki_revisions_page_created ON wiki_revisions (page_id, created_at DESC);
CREATE INDEX ix_wiki_revisions_status_created ON wiki_revisions (status, created_at);
CREATE INDEX ix_wiki_revisions_author ON wiki_revisions (author_id);

ALTER TABLE wiki_pages
    ADD CONSTRAINT fk_wiki_pages_current_revision FOREIGN KEY (current_revision_id)
        REFERENCES wiki_revisions (id) ON DELETE SET NULL;

-- Rebuilt from the content of the approved revision whenever the current revision changes
CREATE TABLE wiki_page_categories (
    page_id       bigint      NOT NULL REFERENCES wiki_pages (id) ON DELETE CASCADE,
    category_slug varchar(80) NOT NULL,
    category_name varchar(80) NOT NULL,
    PRIMARY KEY (page_id, category_slug)
);
CREATE INDEX ix_wiki_page_categories_slug ON wiki_page_categories (category_slug);

-- One row per in-place replacement of a pending revision: the rate limit of an author counts the last 24 hours
CREATE TABLE wiki_revision_replacements (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    author_id  bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_wiki_revision_replacements_author ON wiki_revision_replacements (author_id, created_at);
CREATE INDEX ix_wiki_revision_replacements_created ON wiki_revision_replacements (created_at);
