# Architecture
> `arch_2zzoocvd` · Quality: **approved** · Approved: **yes**

## System
- **style:** modular_monolith
- **deployment_topology:** Single Spring Boot JVM behind managed TLS on Railway (or Render), backed by a managed single-primary PostgreSQL instance. Two independently-deployed client artifacts: a React PWA static bundle (served from Railway static or Spring /static) and an Android APK distributed via Play Store. Both clients talk to the backend exclusively over HTTPS REST.
- **communication_patterns:** Synchronous request/response — JSON over HTTPS/1.1 at /api/v1/*, Bearer JWT authentication in the Authorization header, Stateless API — no server-side session storage; refresh tokens stored in Postgres for revocation, Client-driven refresh on 401; no server push (no WebSocket, no SSE in v1)
- **scalability_strategy:** v1 ships as a single Spring instance — vertical scale (bump Railway resource tier) is the first lever. The API is stateless (JWT verification requires no DB hit), so horizontal scale is a drop-in when CPU or memory ceiling is hit; Postgres becomes the next bottleneck and gets a read replica before a sharding conversation. Expected v1 load is single-digit RPS — scaling is a planning concern, not an implementation blocker.
- **fault_isolation_notes:** Single-service blast radius: a backend crash takes the whole product down. Mitigations: Railway auto-restart on container crash, Postgres is isolated (restarting the app does not touch data), clients degrade to cached React Query data on API failure. Postgres is the SPOF on the data path — managed snapshots + documented restore runbook are the backstop.

## Modules
- **backend_api** (`mod_backend0`) [service] — The Spring Boot REST API. Owns authentication (registration, login, refresh, logout, password reset), expense CRUD, category CRUD, user settings, and monthly aggregation. Enforces authorization (user owns all resources scoped by user_id). Owns the Postgres schema via Flyway migrations. Exposes /api/v1/* and /actuator/health.
  - tech: backend-java-spring-boot, db-postgresql
- **pwa** (`mod_pwaclnt1`) [frontend_app] — The installable React + Vite PWA. Renders the design-approved screen set (Sign In, Sign Up, Dashboard, Add/Edit/List Expense, Categories, Settings, Currency, Forgot). Owns a service worker + Web App Manifest for installability. Consumes the backend REST API; caches server state via React Query. No offline-first mutation queue in v1.
  - tech: frontend-react
  - tickets: story_tsaqxlhg, task_d8buhx29
- **android** (`mod_androidx`) [mobile_app] — The native Android app. Kotlin + Jetpack Compose, single-activity shell, Navigation Compose–routed, ViewModel per screen. Renders the design-approved mobile screens, consumes the backend REST API via Retrofit, persists only the auth session (DataStore). No local expense cache in v1.
  - tech: mobile-android-compose
  - tickets: story_yagqao1v, task_ctiiveqz
- **postgres** (`mod_postgres`) [shared_module] — Managed PostgreSQL 16 instance. The single source of truth for users, expenses, categories, settings, and refresh tokens. Schema owned by the backend via Flyway migrations. Managed by the hosting PaaS (Railway/Render add-on) — the platform handles backups, patch upgrades, TLS, and network isolation.
  - tech: db-postgresql

## Dependencies
- mod_pwaclnt1 → mod_backend0 (runtime)
- mod_androidx → mod_backend0 (runtime)
- mod_backend0 → mod_postgres (runtime)

## Contracts
- (`ctr_restap01`) **Spendly REST API v1** [rest_openapi] module=mod_backend0  spec=.software-factory/architecture/contracts/spendly-api-v1.openapi.yaml
- (`ctr_dbschm01`) **Spendly Postgres schema v1** [db_sql_ddl] module=mod_backend0  spec=backend/src/main/resources/db/migration/

## Data
- **primary_store:** db-postgresql
- **model_style:** relational
- **consistency:** Single-primary strong consistency. Default transaction isolation READ_COMMITTED; expense writes that depend on running totals use SERIALIZABLE (via @Transactional(isolation = Isolation.SERIALIZABLE)) to prevent write-skew in concurrent same-user sessions. Reads of the dashboard month-total query are READ_COMMITTED (acceptably stale for the duration of one query).
- **migrations_tool:** Flyway (plain SQL migrations under backend/src/main/resources/db/migration/V1__init.sql, V2__add_x.sql …). Applied on application startup. Rollback-forward only — a bad migration is fixed by a new V(n+1) migration, never by editing V(n).
- **retention_policy:** v1 retains all user data for the lifetime of the account. Account deletion is a hard delete with cascading FK removal across expenses, categories, settings, and refresh_tokens. Deleted-account recovery is explicitly out of scope — the undo window lives at the UI layer (confirmation dialog), not in the data layer.
- **backup_strategy:** Managed Postgres daily snapshot via Railway (default 7-day retention; upgrade plan for longer). Point-in-time recovery to the snapshot granularity. Documented restore runbook in ops/runbook.md. A monthly `pg_dump` to S3-compatible object storage is recommended once we have real users; not blocking for MVP launch.

## Security
- **auth_strategy:** Email + password credentials, hashed with BCrypt (strength 12). On successful login the backend issues a short-lived access JWT (HS256, 15-minute TTL, user_id + exp + jti claims) plus an opaque refresh token persisted in Postgres (`refresh_tokens` table, 30-day TTL, one-time use, rotated on every refresh). Clients send `Authorization: Bearer <access-jwt>` on every /api/v1/* call except /auth/login, /auth/register, /auth/refresh, /auth/forgot. 401 triggers a client-side refresh; if refresh fails, the client clears tokens and bounces to Sign In. Logout deletes the current refresh token row. (See ADR-004.)
- **authz_model:** Owner-only authorization. Every resource (expense, category, setting) has a user_id column. Every query and mutation is filtered by the authenticated user_id from the JWT; cross-user access returns 404 (not 403, to avoid existence leaks). Authorization is enforced in the service layer, never relying on frontend filtering. No roles, no admin tier in v1.
- **secret_management:** Production secrets (JWT signing key, Postgres connection string, SMTP credentials) live in Railway's secret store, injected as environment variables at container start. Local dev uses .env.local (git-ignored) sourced by docker-compose. The JWT signing key is a 256-bit random value — rotation procedure documented in ops/runbook.md; a rotation invalidates all outstanding access JWTs but refresh tokens survive, so users re-authenticate within 15 minutes rather than being bounced to login.
- **encryption:** TLS 1.2+ for all client↔backend and backend↔Postgres traffic (Railway terminates TLS at the edge and provides TLS to the managed Postgres endpoint). At-rest encryption on Postgres is the platform default (AES-256 on the underlying volume). Passwords stored only as BCrypt hashes. No PII beyond email is stored at v1 scope.
- **audit_logging:** Every auth event (register, login success, login failure, refresh, logout, password-reset request, password-change) is logged at INFO with user_id (where known) and correlation_id in MDC. Every mutation logs the entity_id, operation type, and changed-field summary. Reads are not audited at v1. Logs stream to stdout and are retained by the Railway log pipeline (7–30 days); if longer retention becomes a compliance requirement we ship to Loki or Datadog.
- **threat_model_refs:** 

## Infrastructure
- **hosting:** infra-docker
- **environments:** local, staging, production
- **containerization:** infra-docker
- **observability:** Structured JSON logs to stdout (Logback + logstash-logback-encoder) — every line carries correlation_id, user_id (when authenticated), and MDC context. Railway/Render's log pipeline captures and retains stdout. Spring Actuator /actuator/health is wired into the platform health check; /actuator/info is auth-gated. No Prometheus / Grafana / APM in v1 — add when logs can no longer answer a question (per ADR-008).
- **disaster_recovery:** RPO 24 hours (daily managed snapshot). RTO ~15 minutes — re-deploy container from latest Docker image + restore latest snapshot via Railway dashboard. Runbook documents the exact steps; a quarterly restore drill is strongly recommended. Loss of the Railway account is a tail risk mitigated by: Dockerfile is portable to Render/Fly, Postgres snapshots can be exported monthly, GitHub holds the source of truth.

## Quality
- ✅ At least one module defined
- ✅ All dependency edges reference existing modules
- ✅ Module dependency graph is acyclic
- ✅ Every contract references an existing module
