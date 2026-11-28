# CI/CD

This repo ships five GitHub Actions workflows covering every stack. The three
PR workflows (`backend-ci`, `pwa-ci`, `android-ci`) are the required status
checks on `main`. The two deploy workflows run after merge to `main`.

Source: `.github/workflows/*.yml`. Ticket: `task_e3ktoljs` ("CI/CD pipeline").

## Workflows

| Workflow                 | Trigger                                   | What runs                                                                                           | Required check? |
|--------------------------|-------------------------------------------|-----------------------------------------------------------------------------------------------------|-----------------|
| `backend-ci.yml`         | PR + push to `main` touching `backend/**` | Java 21 (Temurin) + Maven cache + `./mvnw -B verify` (JUnit 5 + Testcontainers → Postgres 16)       | yes             |
| `pwa-ci.yml`             | PR + push to `main` touching `pwa/**`     | Node 20 + `npm ci` + `npm run lint` + `npm run typecheck` + `npm test -- --run` + `npm run build`    | yes             |
| `android-ci.yml`         | PR + push to `main` touching `android/**` | JDK 21 + Android SDK + Gradle cache + `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` | yes         |
| `deploy-backend.yml`     | push to `main` touching `backend/**`      | Build Spring Boot jar → `railway up` → smoke `GET /actuator/health` for 200 + `status:"UP"`         | no (post-merge) |
| `deploy-pwa.yml`         | push to `main` touching `pwa/**`          | Build Vite bundle → `railway up` → smoke `GET /` for 200 + `<title>Spendly</title>` marker          | no (post-merge) |

Each workflow pins its `job.name` to the workflow slug (e.g. `backend-ci`,
`pwa-ci`, `android-ci`) so the names in branch protection are stable even if
the YAML gains more jobs later.

## Backend workflows: gated on `backend/pom.xml`

`backend/` currently contains only `.gitkeep` — the Spring Boot scaffold ships
under a separate ticket (`task_setup_backend`). Both `backend-ci.yml` and
`deploy-backend.yml` guard every real step with:

```yaml
if: steps.scaffold.outputs.present == 'true'
```

where `scaffold.present` is computed from `[ -f backend/pom.xml ]`. This means:

- The job appears on every PR touching `backend/**` and reports success as a
  no-op until `pom.xml` lands. Required-status-check names stay stable.
- Once the backend scaffold ships, the same job starts running
  `./mvnw -B verify` and the Railway deploy without any workflow edit.
- The gate emits a GitHub `::notice::` annotation when it skips so the reason
  is visible in the Actions UI.

## PWA smoke test — what we assert

The PWA renders the Splash wordmark client-side after React hydration, so a
curl of the static bundle only sees `index.html`. The deploy smoke therefore
asserts the SSR-visible marker that proves the shipped `index.html` is the
Spendly splash host document:

```html
<title>Spendly</title>
```

This is the stable Phase 3 token for `scr_splash01`. If a future change moves
the splash to a server-rendered wordmark we can tighten this to
`data-testid="splash-root"` — update the grep in `deploy-pwa.yml` at that
point.

## Backend smoke test — what we assert

`deploy-backend.yml` polls `${BACKEND_URL}/actuator/health` on a 5-second
interval for up to 120 seconds. The job fails if:

- HTTP status != 200 for the entire window, **or**
- HTTP 200 is returned but the body does not include `"status":"UP"`.

Spring Boot's `/actuator/health` endpoint ships with the standard
`application/vnd.spring-boot.actuator...+json` shape; the grep matches
`"status"` → optional whitespace → `:` → optional whitespace → `"UP"` so we
tolerate the actuator's json formatting.

## Required secrets

Configure these on the repo (**Settings → Secrets and variables → Actions**)
before the first deploy. None of them are consumed by PR workflows.

| Secret                         | Used by               | Purpose                                                                  |
|--------------------------------|-----------------------|--------------------------------------------------------------------------|
| `RAILWAY_TOKEN`                | both deploys          | Account token for `railway up`. Create at railway.com/account/tokens.    |
| `RAILWAY_BACKEND_SERVICE_ID`   | `deploy-backend.yml`  | The Railway service id (not slug) of the Spring Boot service.            |
| `RAILWAY_PWA_SERVICE_ID`       | `deploy-pwa.yml`      | The Railway service id (not slug) of the static-hosting service.         |
| `BACKEND_URL`                  | `deploy-backend.yml`  | Public base URL, e.g. `https://spendly-backend.up.railway.app`.          |
| `PWA_URL`                      | `deploy-pwa.yml`      | Public base URL, e.g. `https://spendly.up.railway.app`.                  |

All five are expected in the `production` environment used by the two deploy
jobs. Scope them to the `production` environment rather than repo-wide so PRs
from forks cannot read them.

## Branch protection

See [`branch-protection.md`](branch-protection.md). Required checks:

- `backend-ci`
- `pwa-ci`
- `android-ci`

Also required: **1 approving review**, strict up-to-date branch, and no force
pushes. Branch protection cannot be configured from a PR — a repo admin runs
the commands in `branch-protection.md` once after this PR merges.

## Caching

- `backend-ci` / `deploy-backend`: `actions/setup-java@v4` with `cache: maven`
  (hashes `**/pom.xml` across the repo).
- `pwa-ci` / `deploy-pwa`: `actions/setup-node@v4` with
  `cache-dependency-path: pwa/package-lock.json`.
- `android-ci`: `actions/cache@v4` keyed on
  `android/**/*.gradle*` + `android/gradle/libs.versions.toml`.

## Concurrency

Each workflow sets a `concurrency` group keyed on `github.ref`. PR jobs cancel
superseded runs; deploy jobs do NOT (`cancel-in-progress: false`) so a
redeploy mid-flight finishes its smoke test cleanly before the next one
starts.

## Verification run on the way in

See `.software-factory/development/reports/exec_yao25n9n/yaml-lint.txt` for
the YAML parse log captured while authoring this ticket. The workflows were
not executed on a real runner during authoring; the first real run happens
when this PR triggers each matching path filter.
