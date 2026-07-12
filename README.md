# Ticketing System

A small Jira-style ticket tracker built for a hackathon: teams, epics, tickets with a workflow, comments, email-verified accounts, and a drag-and-drop Kanban board.

- **Backend:** Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation, Flyway), PostgreSQL 16, Argon2id password hashing
- **Frontend:** React 19 + TypeScript (Vite), React Query, react-router, @dnd-kit — compiled SPA is served by the backend
- **Runs with:** Docker Compose (single `Dockerfile`, multi-stage build)

## Prerequisites

**Docker only.** Everything (frontend build, backend build, database) happens inside containers. A JDK / Node.js are needed only for local development and running tests.

## Quick start

```bash
cp .env.example .env         # then set POSTGRES_PASSWORD
docker compose --profile dev up --build
```

| URL | What |
| --- | --- |
| http://localhost:8080 | App (SPA + API) |
| http://localhost:8080/api/health | Health check |
| http://localhost:8025 | Mailpit UI — catches all outgoing email in dev |

First use: **Sign up** in the UI → open the verification link from the Mailpit UI (http://localhost:8025) → log in.

The `dev` profile starts [Mailpit](https://github.com/axllent/mailpit) (a maintained MailHog equivalent) as the SMTP catcher. Without the profile no local SMTP runs — point `SPRING_MAIL_HOST` at a real relay instead (see below).

## Configuration

All configuration is environment-based via `.env` (never committed; `.env.example` documents every variable). No secrets live in git.

| Variable | Purpose | Default |
| --- | --- | --- |
| `POSTGRES_DB` | Database name | `ticketing` |
| `POSTGRES_USER` | Database user | `ticketing` |
| `POSTGRES_PASSWORD` | Database password | — (required) |
| `POSTGRES_PORT` | Host port for PostgreSQL | `5432` |
| `BACKEND_PORT` | Host port for the app | `8080` |
| `SPRING_MAIL_HOST` | SMTP host (`mailhog` = dev catcher; `relay1.dataart.com` for QA) | `mailhog` |
| `SPRING_MAIL_PORT` | SMTP port (`1025` dev, `25` relay) | `1025` |
| `APP_BASE_URL` | Base URL used in verification links | `http://localhost:8080` |
| `APP_MAIL_FROM` | From-address of outgoing mail | `no-reply@ticketing.local` |

## Running tests

Backend (integration tests spin up PostgreSQL via Testcontainers and SMTP via GreenMail — Docker must be running):

```bash
cd backend
./gradlew test
```

Frontend (vitest: board logic, drag-and-drop → PATCH hook with optimistic update/rollback, component render):

```bash
cd frontend
npm install
npm test
```

> **VM-based Docker** (Rancher Desktop, Colima): tell Testcontainers where the socket is, once, in `~/.testcontainers.properties`:
> `docker.host=unix:///Users/<you>/.rd/docker.sock`

## API overview

All endpoints are JSON under `/api`. Everything except health/signup/login/verify/resend requires a session cookie. Errors share one shape: `{timestamp, status, error, message, path}` with proper status codes (400 validation / 401 unauthenticated / 403 unverified email / 404 unknown ids / 409 conflicts).

| Area | Endpoints |
| --- | --- |
| Auth | `POST /api/auth/signup`, `GET /api/auth/verify?token=`, `POST /api/auth/resend`, `POST /api/auth/login`, `POST /api/auth/logout`, `GET /api/auth/me` |
| Teams | `GET/POST /api/teams`, `PATCH/DELETE /api/teams/{id}` — delete blocked (409) while epics/tickets exist |
| Epics | `GET /api/epics?teamId=`, `POST /api/epics`, `PATCH/DELETE /api/epics/{id}` — team immutable, delete blocked (409) while tickets exist |
| Tickets | `GET /api/tickets?teamId=&type=&epicId=&q=` (AND filters, sorted by `modified_at` desc), `GET/PATCH/DELETE /api/tickets/{id}`, `POST /api/tickets` |
| Comments | `GET/POST /api/tickets/{id}/comments` — chronological; commenting never bumps the ticket's `modified_at` |

Business rules worth knowing:

- An epic must belong to the ticket's team; moving a ticket to another team clears its epic unless the payload assigns an epic of the new team.
- `modified_at` only advances on real changes — a no-op save keeps board ordering stable.
- Verification tokens are stored as SHA-256 hashes, expire after 24h, are single-use, and re-issuing invalidates older ones. Unverified users cannot log in (403).

## Architecture

```mermaid
flowchart LR
    Browser["Browser (React SPA)"] -->|"HTTP :8080"| Backend["Spring Boot\n(serves SPA + /api)"]
    Backend -->|JDBC| DB[("PostgreSQL 16")]
    Backend -->|SMTP| Mail["Mailpit (dev)\nor relay (QA)"]
```

### Data model

```mermaid
erDiagram
    TEAMS ||--o{ EPICS : has
    TEAMS ||--o{ TICKETS : has
    TEAMS ||--o{ USERS : "members (optional)"
    EPICS ||--o{ TICKETS : groups
    TICKETS ||--o{ COMMENTS : "cascade delete"
    USERS ||--o{ EMAIL_VERIFICATION_TOKENS : "cascade delete"
    USERS ||--o{ COMMENTS : writes
    USERS ||--o{ TICKETS : "creates / assigned"

    USERS {
        uuid id PK
        varchar email "unique lower(email)"
        text password_hash "Argon2id"
        varchar role "USER | ADMIN"
        boolean email_verified
    }
    TEAMS {
        uuid id PK
        varchar name "unique lower(name)"
    }
    EPICS {
        uuid id PK
        uuid team_id FK
        varchar title
    }
    TICKETS {
        uuid id PK
        uuid team_id FK
        uuid epic_id FK "nullable, same team as ticket"
        varchar type "BUG | TASK | STORY"
        varchar state "BACKLOG..DONE"
        timestamptz updated_at "board sort key"
    }
    COMMENTS {
        uuid id PK
        uuid ticket_id FK
        uuid author_id FK
        text body
    }
```

The schema is owned exclusively by Flyway migrations (`backend/src/main/resources/db/migration`); Hibernate runs with `ddl-auto=validate`.

## Project layout

```
backend/            Spring Boot app (serves the compiled SPA from /static)
  src/main/java/com/ticketing/{auth,team,epic,ticket,comment,config,health}
  src/main/resources/db/migration/   Flyway schema
  src/test/java/                     Testcontainers + GreenMail integration tests
frontend/           Vite + React + TypeScript SPA
  src/api/          typed API client (401 -> login redirect)
  src/board/        Kanban: dnd logic, optimistic move hook, column/card
  src/pages/        login/signup/verify/resend, board, teams, epics, ticket
Dockerfile          multi-stage: npm build -> gradle bootJar -> JRE runtime
docker-compose.yml  db (healthcheck) + backend + mailhog (dev profile)
```

## Local development

```bash
docker compose up db          # database only
cd backend && ./gradlew bootRun
cd frontend && npm run dev    # Vite dev server on :5173, proxies /api -> :8080
```
