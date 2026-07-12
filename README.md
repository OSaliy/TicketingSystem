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
docker compose up --build
```

- App + API: http://localhost:8080
- Health check: http://localhost:8080/api/health

The `db` service has a healthcheck; the backend starts only after PostgreSQL is ready. Flyway migrations run automatically on backend startup.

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
