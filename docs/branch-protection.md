# Branch protection on `main`

AC6 of `task_e3ktoljs` requires branch protection on `main` that enforces the
three CI jobs green and at least one approving review before merge. GitHub
branch protection **cannot be configured from a pull request** — only a repo
admin can apply it via the GitHub UI or the API. This file is the manual-run
contract.

## Required settings

| Setting                                       | Value                                   |
|-----------------------------------------------|-----------------------------------------|
| Require a pull request before merging         | enabled                                 |
| Required approving reviews                    | **1**                                   |
| Dismiss stale pull-request approvals on push  | enabled                                 |
| Require status checks to pass before merging  | enabled                                 |
| Require branches to be up to date before merge| enabled                                 |
| Required status checks                        | `backend-ci`, `pwa-ci`, `android-ci`    |
| Require conversation resolution before merge  | enabled                                 |
| Require linear history                        | enabled (recommended)                   |
| Allow force pushes                            | disabled                                |
| Allow deletions                               | disabled                                |

The status-check names must match the `job.name:` values in the three CI
workflows exactly (`backend-ci`, `pwa-ci`, `android-ci`).

## Apply via `gh` CLI (recommended)

Run once as a repo admin from any checkout, replacing `<OWNER>/<REPO>`:

```bash
gh api -X PUT \
  -H "Accept: application/vnd.github+json" \
  repos/<OWNER>/<REPO>/branches/main/protection \
  -f required_status_checks[strict]=true \
  -F "required_status_checks[contexts][]=backend-ci" \
  -F "required_status_checks[contexts][]=pwa-ci" \
  -F "required_status_checks[contexts][]=android-ci" \
  -f enforce_admins=false \
  -F required_pull_request_reviews[required_approving_review_count]=1 \
  -F required_pull_request_reviews[dismiss_stale_reviews]=true \
  -F required_pull_request_reviews[require_code_owner_reviews]=false \
  -F required_conversation_resolution=true \
  -F required_linear_history=true \
  -F allow_force_pushes=false \
  -F allow_deletions=false \
  -f restrictions=
```

Confirm with:

```bash
gh api repos/<OWNER>/<REPO>/branches/main/protection | jq '{checks: .required_status_checks.contexts, reviews: .required_pull_request_reviews.required_approving_review_count, strict: .required_status_checks.strict}'
```

Expected output:

```json
{
  "checks": ["backend-ci", "pwa-ci", "android-ci"],
  "reviews": 1,
  "strict": true
}
```

## Apply via the GitHub UI

**Settings → Branches → Add branch ruleset / Add protection rule → `main`**.

1. Pattern: `main`
2. Enable *Require a pull request before merging* → Required approvals: `1`;
   tick *Dismiss stale pull-request approvals when new commits are pushed*.
3. Enable *Require status checks to pass before merging*; tick *Require
   branches to be up to date before merging*; add
   `backend-ci`, `pwa-ci`, `android-ci`.
4. Enable *Require conversation resolution before merging*.
5. Enable *Require linear history* (recommended).
6. Ensure *Allow force pushes* and *Allow deletions* are off.

## Scope note

- The first run of each CI workflow has to land on `main` (or a PR targeting
  it) before GitHub will let you select the check name in the required-checks
  UI. If the admin applies protection before the first PR run, use the API
  form — it accepts arbitrary context strings and pre-populates the list.
- `backend-ci` is the required-check name even while `backend/pom.xml` is
  absent. The gated job still reports success as a no-op for PRs not touching
  backend, so this does not block unrelated merges.
