# ADR-002: Use PostgreSQL with Flyway migrations as the primary store

> `adr_towguxo5` · Status: **accepted** · Authority: human_decided · Owner: tech-lead

## Context
The PRD pre-declares Postgres as the database. Spendly's domain is relational and transactional: users own expenses and categories; expenses reference categories by foreign key; monthly totals are aggregations; multi-device sync requires read-after-write consistency. We need a versioned schema evolution story because the API is already the integration contract for an Android app and PWA — undisciplined schema changes break clients.

## Decision
Adopt PostgreSQL 16 as the single primary store. Manage schema with Flyway (SQL-based, versioned migrations under src/main/resources/db/migration/V1__init.sql, V2__add_x.sql …). Run migrations on application startup in all environments. Use Testcontainers with a real Postgres image for integration tests; never mock the repository layer. No separate read replica, no caching layer, no secondary store in v1.

### Rationale
Postgres is the default relational database for a reason — ACID transactions, mature SQL, JSONB for the occasional semi-structured field, and excellent tooling. The domain is relational, not document-shaped. Flyway over Liquibase because: Flyway's migrations are plain SQL (what will actually run in prod), Liquibase's XML/YAML changeSets are an extra abstraction layer that rots. Testing against a real Postgres via Testcontainers (per the documented `no mocked database` feedback) is non-negotiable — mock-based tests pass while prod migrations fail.

## Alternatives considered
- ★ **PostgreSQL + Flyway**
  - Chosen. Single Postgres instance, SQL migrations, Spring Data JPA on top, Testcontainers in tests.
  - + ACID + strong consistency match the finance domain
  - + Flyway migrations are just SQL — exactly what runs in prod
  - + Spring Boot auto-wires DataSource, Flyway, and Testcontainers with near-zero config
  - + Managed Postgres add-ons on Railway/Render handle backups, version upgrades, point-in-time recovery
  - - Schema migrations block startup; a bad migration takes down the API
  - - Single instance is a single point of failure — mitigated by managed-Postgres snapshots for v1
-   **Liquibase instead of Flyway**
  - XML/YAML/JSON changeSets with rollback metadata.
  - + First-class rollback story
  - + Database-agnostic (not that we need it)
  - - Extra abstraction — changeSets are not what runs in prod; debugging requires generating the SQL
  - - Rollback-forward is almost always safer than rollback-back for data; the 'rollback' sell is weaker than it sounds
-   **MongoDB**
  - Document database.
  - + Flexible schema
  - + Popular
  - - Expense tracker is relational — users own expenses, expenses reference categories. Document model fights the domain.
  - - Cross-document transactions are second-class; Postgres gives them for free
  - - Aggregations (month totals, category sums) are more cumbersome than Postgres GROUP BY

## Consequences
- Positive: One database, one migration tool — minimum moving parts
- Positive: Testcontainers in CI catches migration + query bugs that mocks hide
- Positive: Aggregation queries (monthly category totals) are a single GROUP BY, not a map-reduce pipeline
- Negative: A bad migration can brick the API on startup — need a migration-review habit
- Negative: No read replica in v1 means every query hits the primary; fine at MVP traffic, revisit at scale

## Trade-offs
Chose simplicity over flexibility. If the domain were truly semi-structured (user-defined custom fields per category, say), MongoDB would merit a second look. It is not.

## Related catalog entries
- `db-postgresql`
