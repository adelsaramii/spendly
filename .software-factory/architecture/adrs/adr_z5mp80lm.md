# ADR-008: Observability v1: structured stdout logs + Spring Actuator; defer metrics and tracing

> `adr_z5mp80lm` · Status: **accepted** · Authority: human_decided · Owner: tech-lead

## Context
The backend needs minimum viable observability so that when something breaks in production we can find out what happened. Scope: a single service on Railway/Render with single-digit RPS, solo operator. We need to answer three questions in an incident: (1) is the service alive? (2) is the DB alive? (3) what did the request that failed actually do? What we do not need: distributed tracing across services (there is one service), per-endpoint latency histograms against SLOs (there are no SLOs), or a full APM vendor contract.

## Decision
Ship structured JSON log output to stdout using Logback + logstash-logback-encoder. Every log line has: timestamp, level, logger, message, correlation_id, user_id (when authenticated), and any MDC context. Expose Spring Boot Actuator's `/actuator/health` (liveness + readiness + DB ping) and `/actuator/info` endpoints — the latter two gated to authenticated admin only. Railway/Render's log pipeline captures stdout for retention + search. Do NOT stand up Prometheus, Grafana, Loki, OpenTelemetry collectors, or a vendor APM in v1. Add them when the first time a latency question cannot be answered from logs alone.

### Rationale
Logging to stdout + Actuator health is the minimum that gives you production diagnosability. The PaaS log pipeline (Railway, Render, Fly) is already paid-for — adding Loki or Datadog on day one is paying for infrastructure to re-collect data the PaaS already has. Prometheus + Grafana is five pieces of infrastructure (Prometheus, node-exporter, scrape config, Grafana, alertmanager) to answer questions that logs answer at MVP traffic. Deferring is not neglect; it is matching infra cost to actual need. The correlation_id in every log line lets us trace a request across multiple log lines without a tracing system. When latency or capacity questions arise that logs cannot answer, we add metrics then.

## Alternatives considered
- ★ **Structured stdout JSON logs + Actuator (no metrics/tracing in v1)**
  - Chosen. Logback → stdout → Railway log pipeline; Actuator health for the deploy's health check.
  - + Zero extra infrastructure to run or pay for
  - + PaaS log viewer gives search + tail out of the box
  - + Correlation id in MDC lets us thread a single request through its log output
  - + Actuator `/health` wires straight into Railway's health probe
  - - No latency histograms — latency questions require ad-hoc log parsing or wall-clock from the client
  - - Log search at high volume is slow on PaaS viewers; if traffic grows, switch to a shipper (Loki, CloudWatch, Datadog)
-   **Full OpenTelemetry + Prometheus + Grafana + Loki**
  - Standard open-source observability stack, self-hosted or managed.
  - + Three pillars (logs, metrics, traces) from day one
  - + Industry-standard; portable across vendors
  - - Five pieces of infra to stand up and maintain for a single-service solo-dev MVP
  - - Nothing to observe yet; dashboards would be solving problems we do not have
  - - Cost — Grafana Cloud / Datadog tiers add real spend to a $0-revenue project
-   **Managed APM (Datadog / New Relic / Sentry-APM)**
  - Vendor APM agent attached to the Spring app.
  - + Rich UI, flame graphs, distributed tracing — minutes to install
  - + Error tracking + perf tracking in one pane
  - - Monthly cost starts around $15/mo per host and climbs with retention
  - - Agent is another moving part in the JVM
  - - Sentry (error-only, free tier) is a reasonable future add — but not required for v1 alive/dead monitoring

## Consequences
- Positive: No infra bill for observability; nothing to run or patch
- Positive: Day-one logs are structured and searchable, not println
- Positive: Easy upgrade path — we can ship logs to Loki/Datadog later without rewriting application code
- Negative: Latency questions are hard until we add metrics
- Negative: PaaS log retention is capped (Railway: 7–30 days depending on plan) — long-tail debugging requires exporting or shipping sooner than later

## Trade-offs
Chose matching infra cost to actual observability need over 'production-grade from day one'. An APM would be nicer; it would also be the first subscription on a $0-revenue project.

## Related catalog entries
- `backend-java-spring-boot`
