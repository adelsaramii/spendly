# ADR-007: Deploy the backend + Postgres on Railway (or Render) with Docker + GitHub Actions CI

> `adr_adzegdw4` · Status: **accepted** · Authority: human_decided · Owner: tech-lead

## Context
We need to ship a Spring Boot container + a managed Postgres + the PWA's static bundle for v1. Solo developer, personal-finance side project, expected traffic measured in single-digit RPS. The deployment target should: accept a Dockerfile, provision managed Postgres with daily backups, auto-TLS a custom domain, surface logs without extra infrastructure, and cost under $20/mo at idle. No Kubernetes, no Terraform, no on-call rotation.

## Decision
Host the Spring Boot backend on Railway as a Dockerfile-built service with a managed Postgres add-on provisioned alongside. Push to `main` via GitHub Actions triggers a Railway deploy. Static PWA bundle is also deployed to Railway as a sibling static service (or served from Spring's `/` route — choose based on asset size in Phase 5). Secrets live in Railway's secret store, referenced via `${{ secrets.X }}` in deploy config. Local dev uses `docker-compose up` (Spring + Postgres) with Flyway migrations applied on container start. Render is an interchangeable fallback if Railway's pricing or terms change; both platforms accept the same Dockerfile.

### Rationale
Railway and Render are the right abstraction layer for a solo-dev v1 MVP: more control than PaaS-above-Node (Vercel), far less ceremony than Kubernetes. Dockerfile-based deploys mean the production artifact matches what runs locally. Managed Postgres with backups and version upgrades removes the single highest-stakes ops task (keeping the DB alive and not losing data) from the developer's plate. GitHub Actions is the default CI story paired with these PaaSes. Fly.io is a strong equal — the pick comes down to Railway's slightly simpler UI and more generous starter Postgres tier. Self-hosted VPS (Hetzner/DO) costs less at idle but costs much more in attention (OS patches, TLS cert renewals, Postgres version upgrades, backup verification) — wrong trade for a solo side project. AWS ECS + RDS is the right answer at scale; it is wrong at v1 because the complexity cost is real and the scale justification is not.

## Alternatives considered
- ★ **Railway (primary) / Render (fallback) + Docker + GitHub Actions**
  - Chosen. Dockerfile deploys, managed Postgres add-on, git-push CI/CD.
  - + Zero-to-deployed in ~15 minutes from a Dockerfile
  - + Managed Postgres handles backups, version upgrades, TLS
  - + Logs, metrics, environment variables, custom domains all in one dashboard
  - + Portable — same Dockerfile runs on Render or Fly.io if Railway terms change
  - - Per-GB-hour pricing can surprise once you have real traffic; monitor and alarm on cost
  - - Vendor-specific dashboard; infra-as-code story is weaker than Terraform-on-cloud
-   **Self-hosted VPS (Hetzner / DigitalOcean) + docker-compose**
  - Rent a $5–10/mo VPS, run docker-compose, nginx-reverse-proxy, certbot, pgBackRest.
  - + Lowest cost at idle ($5/mo)
  - + Full control; no vendor lock-in
  - - You own OS patches, kernel upgrades, firewall rules, TLS cert renewals, Postgres version migrations, backup verification — all of which are not writing product code
  - - A failed overnight unattended-upgrade can take the app down with no automatic recovery
  - - Wrong trade-off for a solo-dev side project
-   **AWS ECS Fargate + RDS Postgres + ALB + Secrets Manager**
  - Production-grade cloud with container orchestration and managed Postgres.
  - + Infinitely scalable; audit-friendly; well-understood by hiring pipelines
  - + Terraform-friendly; fully reproducible infra
  - - Baseline cost $60+/mo with RDS + ALB + NAT + Fargate idle time
  - - IAM + VPC + security groups + task definitions = weeks of learning for a solo dev whose problem could be solved by `fly deploy`
  - - Massive overkill for v1
-   **Fly.io**
  - Globally-distributed Dockerfile PaaS with Fly Postgres.
  - + Excellent CLI; edge-region deploys; scale-to-zero machines
  - + Fly Postgres has reasonable pricing and backup story
  - - Fly Postgres historically had rougher ops than Railway/Render managed add-ons
  - - CLI-first — less friendly to a dashboard-only workflow

## Consequences
- Positive: ~15min to a live URL on first deploy
- Positive: Backups + TLS + log pipeline + env var store — all in one vendor, zero bespoke config
- Positive: Dockerfile portability means the migration path to self-hosted or AWS later is low-risk
- Negative: Railway cost scales with GB-hours; a runaway memory leak could bill meaningfully — add a cost alarm on day one
- Negative: Infra-as-code story is weak; if we outgrow Railway, we are re-authoring deploy config

## Trade-offs
Chose developer-experience and ops-simplicity over cost-at-scale. At MVP traffic Railway will cost under $20/mo; at 10x that we revisit.

## Related catalog entries
- `infra-docker`
- `infra-github-actions`
