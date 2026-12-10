# Lorecaravan

A gamer community site: MMORPG builds and crafting recipes, wiki, forum, game recommendations and an indie showcase.
Built as a modular monolith with Spring Boot 4.2, Spring Modulith, Thymeleaf and HTMX.

## Requirements

- JDK 21
- Docker (PostgreSQL 16 and Redis 7 for local runs; Testcontainers for tests)

## Run locally

```bash
docker compose up -d
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Open http://localhost:8081. Mailpit (catches all outgoing e-mail in dev, e.g. verification and password reset links) has its web UI at http://localhost:8025 (SMTP on 1025). (Swagger UI: http://localhost:8081/swagger-ui.html). PostgreSQL is published on host port 5433, Redis on 6379. To run the app itself in Docker: `docker compose --profile app up --build`.

## Test

```bash
./mvnw verify
```

Tests use Testcontainers, so Docker must be running. Module docs are generated into `target/spring-modulith-docs`.

## Database

`V1__init.sql` installs the `unaccent` and `pg_trgm` extensions; the application DB user must own the database (or the extensions must be pre-installed).

## Modules

`account`, `catalog`, `build`, `wiki`, `discussion`, `recommendation`, `indie`, `moderation`, `search`, `notification`, `shared` (open), `web`.

## Accounts and security

Registration, login (e-mail or username), e-mail verification, password reset, roles (USER, EDITOR, DEVELOPER, MODERATOR, ADMIN) and public profiles live in the `account` module. Authentication is stateless: a 15-minute JWT (`LC_ACCESS`) plus a rotating 14-day refresh token (`LC_REFRESH`), both HttpOnly SameSite=Lax cookies. CSRF protection is on; HTMX requests get the token from the layout's `<meta name="_csrf">` via `static/js/app.js`.

Environment variables (see `.env.example`):

| Variable | Purpose |
| --- | --- |
| `JWT_SECRET` | HS256 secret, at least 32 bytes. Dev has a built-in default; prod refuses to start without it, and also rejects the dev default and any `change-me` placeholder (generate one with `openssl rand -base64 48`). |
| `BASE_URL` | Site URL used in e-mail links (prod, no default; dev: http://localhost:8081). |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | SMTP server (prod uses STARTTLS). Dev default is Mailpit on localhost:1025. |
| `MAIL_FROM` | Sender address (default `no-reply@lorecaravan.semiheren.com`). |

In dev run `docker compose up -d` and read the verification mails at http://localhost:8025.
