# Ticketing System

Ticket management app. Spring Boot backend + React (Vite) frontend + PostgreSQL, all run via Docker Compose. The compiled SPA is served by the backend (single app container).

## Stack

- **Backend:** Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation, Flyway), Argon2 password hashing
- **Frontend:** Vite + React + TypeScript
- **Database:** PostgreSQL 16
- **Build/Run:** Gradle, Docker Compose

## Quick start (Docker)

```bash
cp .env.example .env   # then edit POSTGRES_PASSWORD
docker compose --profile dev up --build
```

- App + API: http://localhost:8080
- Health check: http://localhost:8080/api/health
- Mailpit (dev mail catcher UI): http://localhost:8025

The `db` service has a healthcheck; the backend starts only after PostgreSQL is ready. Flyway migrations run automatically on backend startup.

The `dev` profile starts **Mailpit**, which catches all outgoing mail (MailHog equivalent). Without the profile no SMTP server runs locally — set `SPRING_MAIL_HOST=relay1.dataart.com` / `SPRING_MAIL_PORT=25` in `.env` to use the real relay (QA).

## Authentication

Signup → verification email → verify → login (session cookie). Unverified users cannot log in. All `/api/**` endpoints except the ones below require a session (401 otherwise).

| Endpoint | Method | Purpose |
| --- | --- | --- |
| `/api/auth/signup` | POST | `{email, password (≥8), displayName}` → creates unverified user, sends email |
| `/api/auth/verify?token=…` | GET | Marks email verified; token is single-use, expires in 24h |
| `/api/auth/resend` | POST | `{email}` → new verification link (invalidates old ones) |
| `/api/auth/login` | POST | `{email, password}` → session cookie; 403 if email not verified |
| `/api/auth/logout` | POST | Invalidates session |
| `/api/auth/me` | GET | Current user (requires session) |

Passwords are hashed with Argon2id; verification tokens are stored as SHA-256 hashes.

## Backend tests

Integration tests use Testcontainers (PostgreSQL) + GreenMail (SMTP) and need a running Docker daemon:

```bash
cd backend
./gradlew test
```

With a VM-based Docker (Rancher Desktop, Colima) point Testcontainers at the socket once in `~/.testcontainers.properties`:

```properties
docker.host=unix:///Users/<you>/.rd/docker.sock
```

## Local development

Backend (needs a running PostgreSQL, e.g. `docker compose up db`):

```bash
cd backend
./gradlew bootRun
```

Frontend dev server (proxies `/api` to `localhost:8080`):

```bash
cd frontend
npm install
npm run dev
```

## Project layout

```
backend/    Spring Boot app (serves the compiled SPA from /static)
frontend/   Vite + React + TypeScript SPA
Dockerfile  Multi-stage build: frontend -> backend jar -> JRE runtime
```

## Configuration

All environment variables live in `.env` (see `.env.example`). `.env` is gitignored — never commit secrets.

| Variable            | Purpose                    | Default     |
| ------------------- | -------------------------- | ----------- |
| `POSTGRES_DB`       | Database name              | `ticketing` |
| `POSTGRES_USER`     | Database user              | `ticketing` |
| `POSTGRES_PASSWORD` | Database password          | —           |
| `POSTGRES_PORT`     | Host port for PostgreSQL   | `5432`      |
| `BACKEND_PORT`      | Host port for the backend  | `8080`      |
