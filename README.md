# Spendly

Multi-user personal expense tracker. Users log expenses (amount, category, date, note) and see running totals by category.

## Architecture

Modular monolith, three deployable artifacts:

- `backend/` — Spring Boot (Java 21) REST API backed by PostgreSQL 16
- `pwa/` — React 18 + Vite installable PWA (see [`pwa/README.md`](pwa/README.md))
- `android/` — Kotlin + Jetpack Compose native app (see [`android/README.md`](android/README.md))

All clients talk to the backend over HTTPS REST at `/api/v1/*` with Bearer JWT auth.

See `.software-factory/architecture/architecture.json` for the full spec and ADRs.

## Status

Scaffolded by the Autonomous Software Factory. Implementation in progress — see `.software-factory/development/` for execution plan and attempt reports.
