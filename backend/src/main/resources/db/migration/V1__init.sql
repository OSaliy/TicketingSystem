-- Phase 1: initial schema. Owned exclusively by Flyway (ddl-auto=validate).

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS citext;

-- ---------------------------------------------------------------- teams
CREATE TABLE teams (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name        varchar(100) NOT NULL,
    description text,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX ux_teams_name_lower ON teams (lower(name));

-- ---------------------------------------------------------------- users
CREATE TABLE users (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email          varchar(320) NOT NULL,
    password_hash  text         NOT NULL,
    display_name   varchar(100) NOT NULL,
    role           varchar(20)  NOT NULL DEFAULT 'USER'
                   CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN')),
    email_verified boolean      NOT NULL DEFAULT false,
    team_id        uuid         REFERENCES teams (id) ON DELETE SET NULL,
    created_at     timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX ux_users_email_lower ON users (lower(email));
CREATE INDEX ix_users_team ON users (team_id);

-- ------------------------------------------- email_verification_tokens
CREATE TABLE email_verification_tokens (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash text        NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX ux_evt_token_hash ON email_verification_tokens (token_hash);
CREATE INDEX ix_evt_user ON email_verification_tokens (user_id);

-- ---------------------------------------------------------------- epics
CREATE TABLE epics (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id     uuid         NOT NULL REFERENCES teams (id) ON DELETE CASCADE,
    title       varchar(200) NOT NULL,
    description text,
    created_by  uuid         REFERENCES users (id) ON DELETE SET NULL,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now()
);

CREATE INDEX ix_epics_team ON epics (team_id);

-- -------------------------------------------------------------- tickets
CREATE TABLE tickets (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id     uuid         NOT NULL REFERENCES teams (id) ON DELETE CASCADE,
    epic_id     uuid         REFERENCES epics (id) ON DELETE SET NULL,
    title       varchar(200) NOT NULL,
    description text,
    type        varchar(20)  NOT NULL
                CONSTRAINT chk_tickets_type CHECK (type IN ('BUG', 'TASK', 'STORY')),
    state       varchar(20)  NOT NULL DEFAULT 'BACKLOG'
                CONSTRAINT chk_tickets_state
                CHECK (state IN ('BACKLOG', 'TODO', 'IN_PROGRESS', 'IN_REVIEW', 'DONE')),
    assignee_id uuid         REFERENCES users (id) ON DELETE SET NULL,
    created_by  uuid         REFERENCES users (id) ON DELETE SET NULL,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now()
);

CREATE INDEX ix_tickets_team ON tickets (team_id);
CREATE INDEX ix_tickets_epic ON tickets (epic_id);
CREATE INDEX ix_tickets_assignee ON tickets (assignee_id);
CREATE INDEX ix_tickets_state ON tickets (state);

-- ------------------------------------------------------------- comments
-- Deleting a ticket cascades to its comments.
CREATE TABLE comments (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id  uuid        NOT NULL REFERENCES tickets (id) ON DELETE CASCADE,
    author_id  uuid        REFERENCES users (id) ON DELETE SET NULL,
    body       text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_comments_ticket ON comments (ticket_id);
