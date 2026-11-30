# ADR-001: Use Spring Boot (Java) for the backend API

> `adr_yhzjfoxr` · Status: **accepted** · Authority: human_decided · Owner: tech-lead

## Context
The PRD pre-declares Java as the backend language and REST as the API protocol. Spendly's backend is a multi-user REST API serving an Android app and a PWA, with a Postgres primary store. We need a mature Java web framework that: (a) owns HTTP routing, DI, validation, and transaction management; (b) pairs cleanly with Postgres (JPA/JDBC); (c) has first-class Spring Security for the auth story; (d) can be containerized and deployed to a PaaS (Railway/Render) with zero exotic machinery. The team is one developer — operational simplicity and mainstream knowledge beats exotic performance wins.

## Decision
Adopt Spring Boot 3.x on Java 21 (LTS). Build with Gradle (Kotlin DSL). Use Spring Web (MVC, blocking I/O — not WebFlux), Spring Data JPA for persistence, Spring Security for auth, Spring Validation for request validation, and Spring Actuator for health/liveness endpoints. Package as a single fat JAR, run in a Docker container, deploy to Railway or Render with a managed Postgres add-on.

### Rationale
Spring Boot is the only mainstream Java web framework in the knowledge catalog and the industry standard for this shape of app. It is boring technology in the Dan McKinley sense — well-understood, well-documented, enormous talent pool, long LTS support. Spring Data JPA removes 80% of the data-access boilerplate against Postgres. Spring Security + BCrypt + JWT is a documented, well-trodden path. WebFlux is tempting for scale but adds reactive complexity that a solo-dev v1 does not need; MVC's blocking model is plenty fast at tens of RPS. Java 21 LTS gives us virtual threads for future concurrency wins without rewriting as reactive.

## Alternatives considered
- ★ **Spring Boot 3.x on Java 21**
  - Chosen. Blocking MVC, Spring Data JPA, Spring Security, Gradle Kotlin DSL, fat JAR in Docker.
  - + Industry standard — largest Java talent pool, deepest docs and StackOverflow coverage
  - + Spring Security handles the auth flow (BCrypt, JWT filter chain, CSRF, CORS) without inventing primitives
  - + Spring Data JPA removes repetitive CRUD code; drops to raw JPQL or native SQL when needed
  - + Mature Testcontainers + JUnit 5 story — real Postgres in tests
  - + Fat-JAR + Dockerfile deploys to any PaaS without vendor-specific adapters
  - - Startup time ~3–5s; cold starts matter if we ever move to scale-to-zero serverless (we are not)
  - - Heavier memory footprint than Micronaut/Quarkus (~200MB RSS idle) — fine for Railway/Render tiers
  - - Reflection-heavy; native-image (GraalVM) builds are extra work if we ever need them
-   **Micronaut or Quarkus**
  - Modern JVM frameworks with compile-time DI, faster startup, smaller memory footprint, first-class GraalVM native image.
  - + Startup in milliseconds; small memory footprint well-suited to scale-to-zero platforms
  - + Compile-time DI catches wiring errors at build time instead of runtime
  - + Strong Kubernetes / serverless story if we ever go there
  - - Smaller ecosystem — fewer StackOverflow answers, fewer Baeldung tutorials, fewer libraries that work out-of-box
  - - Spring Security has no direct equivalent; auth tooling is thinner
  - - Not in the knowledge catalog — picking it means off-catalog risk
  - - Solving problems nobody else has — cost of innovation tokens we do not have
-   **Plain Jakarta EE (Payara / WildFly) or vert.x**
  - Lower-level Java server stacks without Spring's opinionation.
  - + Full control; no magic autoconfiguration
  - + vert.x is genuinely fast for reactive workloads
  - - Rebuilding what Spring Boot gives for free — HTTP routing, DI, config, security filter chain, data layer glue
  - - Solo dev + v1 timeline makes this a non-starter

## Consequences
- Positive: Fastest path from PRD to deployed backend with well-trodden patterns
- Positive: Clear hiring/mentoring story if the team ever grows
- Positive: Spring Data + Flyway + Testcontainers forms a complete, test-covered data layer
- Positive: Actuator endpoints wire straight into Railway/Render health checks
- Negative: Spring's autoconfiguration can be opaque; the first production bug that is 'why did Spring auto-wire THIS bean' takes an afternoon to debug
- Negative: Startup time rules out scale-to-zero platforms like Cloudflare Workers / Vercel Functions

## Trade-offs
Chose mainstream + boring over fast + lean. Micronaut would win on startup benchmarks and memory, but we trade those wins for Spring's ecosystem depth, Spring Security's auth story, and the solo developer not having to invent primitives.

## Related catalog entries
- `backend-java-spring-boot`
