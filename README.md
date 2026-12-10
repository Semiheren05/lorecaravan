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

Open http://localhost:8081 (Swagger UI: http://localhost:8081/swagger-ui.html). PostgreSQL is published on host port 5433, Redis on 6379. To run the app itself in Docker: `docker compose --profile app up --build`.

## Test

```bash
./mvnw verify
```

Tests use Testcontainers, so Docker must be running. Module docs are generated into `target/spring-modulith-docs`.

## Database

`V1__init.sql` installs the `unaccent` and `pg_trgm` extensions; the application DB user must own the database (or the extensions must be pre-installed).

## Modules

`account`, `catalog`, `build`, `wiki`, `discussion`, `recommendation`, `indie`, `moderation`, `search`, `notification`, `shared` (open), `web`.
