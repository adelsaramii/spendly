# ADR-003: Expose a versioned REST API (JSON over HTTPS)

> `adr_yi1x7qot` · Status: **accepted** · Authority: human_decided · Owner: tech-lead

## Context
The PRD pre-declares REST as the API protocol. Two clients consume the API: a native Android app and an installable PWA. Both are user-facing and request-driven (no streaming, no server push beyond optional polling). The API surface is small — auth, expenses CRUD, categories CRUD, totals, settings. The client-server contract needs to be explicit and versionable because we cannot ship a server schema change that silently breaks an older installed app.

## Decision
Expose a REST API served over HTTPS at `/api/v1/*`. Request and response bodies are JSON. Authentication via `Authorization: Bearer <access-jwt>` header. Standard HTTP semantics: 2xx success, 4xx client error with a stable problem shape (`{ code, message, details? }`), 5xx server error. Document the contract with OpenAPI 3.1 (springdoc-openapi), served at `/api/v1/docs`. Version by URL path prefix (`/v1`), not by Accept header. No GraphQL, no gRPC, no WebSocket in v1.

### Rationale
REST is the lowest-common-denominator API for two heterogeneous clients that both already have best-in-class HTTP tooling (OkHttp on Android, fetch on web). URL-path versioning is the simplest and most debuggable choice — `/v1` vs `/v2` is visible in logs, proxy rules, and browser devtools without sniffing headers. OpenAPI generated from Spring controller annotations stays in sync with code because the controller IS the source. GraphQL would be interesting for a UI with wide, sparse query patterns; this UI has 5 screens and a handful of endpoints — GraphQL's per-client flexibility is overkill and introduces a resolver layer we would maintain for no win. gRPC is wrong for a PWA (browsers lack native HTTP/2 trailers).

## Alternatives considered
- ★ **REST + JSON + OpenAPI, URL-path versioned**
  - Chosen. /api/v1/*, Bearer JWT, problem-shaped errors, springdoc-openapi auto-docs.
  - + Universally understood by both clients, both toolchains, any future webhook integrator
  - + springdoc-openapi keeps docs in lock-step with controller signatures
  - + URL-prefix versioning is the most debuggable in logs and proxies
  - + Easy to cache, easy to curl, easy to mock in tests
  - - Naïve REST invites N+1 fetch patterns from chatty clients — mitigated by including related data in response DTOs where sensible
  - - No built-in subscriptions / server push — acceptable; no v1 feature requires it
-   **GraphQL**
  - Single endpoint, client-specified query shape, strong schema.
  - + Clients query exactly what they render; no over/under-fetching
  - + Introspective schema with strong typing
  - - Caching, logging, and rate-limiting all become harder because every query hits one endpoint
  - - Resolver layer is new surface area to build and maintain
  - - The actual API surface here is tiny — GraphQL's flexibility pays off for complex, varied read patterns we do not have
  - - No PWA / Android library is as simple as fetch / OkHttp
-   **gRPC + grpc-web**
  - Binary protocol, generated clients, streaming.
  - + Fast binary serialization; typed clients generated from .proto
  - + Great for internal microservice-to-microservice calls
  - - Browsers need grpc-web proxy; curl-ability is gone; devtools debugging is hard
  - - Overkill for a single-service app with tens of RPS
  - - Native Android works fine but the PWA story hurts

## Consequences
- Positive: Debuggable contract — curl and browser devtools work out of the box
- Positive: Easy to add a /v2 later without breaking installed /v1 clients
- Positive: OpenAPI doc page gives a human-readable contract to share with future contributors
- Negative: No first-class subscriptions — if real-time multi-device sync becomes a requirement, we add Server-Sent Events or long-polling, not rewrite the API
- Negative: Clients that need composite data fetch 2–3 endpoints per screen — bounded by the small screen count

## Trade-offs
Chose universality and debuggability over query flexibility. The API shape is small enough that GraphQL's main benefits do not materialize.

## Related catalog entries
- `backend-java-spring-boot`
