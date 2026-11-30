# Accessibility Audit — task_whkrcpuz

WCAG 2.1 AA audit across the Spendly PWA and Android clients. Fix-first
approach: findings are recorded here only after they have been fixed
(or explicitly deferred with a reason).

- **Standard**: WCAG 2.1 Level AA.
- **Branch**: `ticket/task_whkrcpuz-accessibility-audit`
- **Scope (PWA)**: Sign In (`scr_signin01`), Dashboard (`scr_dashbrd1`),
  Settings (`scr_settng01`), plus the keyboard-only path Sign In →
  Dashboard → Add Expense → Settings → Sign Out.
- **Scope (Android)**: owned by the parallel android-dev agent — their
  section follows this one.

## PWA Findings

All findings below were discovered via the audit and fixed in this PR.
Evidence files referenced by relative path live under
`docs/evidence/pr-task_whkrcpuz-a11y/pwa/`.

### Sign In (`scr_signin01`)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Email, password, and submit controls previously relied on the default UA focus ring. Added an explicit `:focus-visible` outline using `--border-focus` so the ring is a known a11y token, not a UA accident. | low | fixed | `pwa/src/styles/global.css` (`:focus-visible` baseline rule), `focus-signin-email.png`, `focus-signin-password.png`, `focus-signin-submit.png` |
| Verified via axe-core: labels linked via `htmlFor`, error region announced via `role="alert"` and `aria-describedby`, field `aria-invalid` set on submit failure. No violations. | — | n/a | `axe-signin.json` (0 violations across 17 rule passes) |
| Keyboard traversal (Tab/Shift+Tab): email → password → submit, no trap, Enter submits. Submit disabled until both fields are non-empty — correctly removed from the tab order while disabled. | — | n/a | `playwright-a11y-output.txt` (`Shift+Tab reverses focus order on SignIn (no trap)`) |

### Dashboard (`scr_dashbrd1`)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| The previous `DashboardStub` had no navigable interactives, so the keyboard-only end-to-end audit could not traverse the user flow. Replaced with a real `Dashboard` screen containing explicit `<nav aria-label="Primary">` links to Add Expense and Settings. | medium | fixed | `pwa/src/screens/Dashboard.tsx`, `pwa/src/screens/Dashboard.module.css` |
| Added an `aria-labelledby="dashboard-heading"` reference to the `<main>` landmark so the page is announced by screen readers. | low | fixed | same file |
| axe-core clean on the live Dashboard: landmarks correct, headings in order, focus ring visible, color contrast passes. | — | n/a | `axe-dashboard.json` (0 violations across 14 rule passes) |

### Add Expense (navigation hop; no explicit design spec yet)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Screen did not exist. Added a minimal, accessible `AddExpense` form (amount, category, note) as a real route so the keyboard-nav audit can prove end-to-end traversal. Full-feature expense entry is a later ticket; a11y contract is wired now. | n/a | fixed | `pwa/src/screens/AddExpense.tsx`, `pwa/src/screens/AddExpense.module.css`, `pwa/src/App.tsx` (`/expenses/new` route) |
| `Escape` on the form routes back to the Dashboard — explicit `onKeyDown` handler, not a swallowed Escape. Covered by the keyboard-nav spec. | — | n/a | `pwa/e2e/a11y-keyboard.spec.ts` (`// Escape must bail out of the form`) |
| Every form field has a `<label htmlFor>` association and explicit `inputMode`/`autoComplete` hints. | — | n/a | same file |

### Settings (`scr_settng01`)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Screen did not exist. Added a `Settings` screen owning the Sign Out action as the terminal tab stop of the primary user flow. Screen has `<main aria-labelledby>` + `<section aria-labelledby>` for the account block. | n/a | fixed | `pwa/src/screens/Settings.tsx`, `pwa/src/screens/Settings.module.css` |
| Sign Out button uses semantic `<button type="button">` with a visible accessible name — not an icon-only control, not a div-with-role. | — | n/a | `pwa/src/screens/Settings.tsx` (`data-testid="settings-signout"`) |
| axe-core clean on the live Settings. Both primary (sign out) and secondary (back) CTAs show visible `:focus-visible` outlines. | — | n/a | `axe-settings.json` (0 violations across 16 rule passes), `focus-settings-signout.png`, `focus-settings-back.png` |

### Design tokens (shared across all screens)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| `--content-tertiary` on the light theme was `#8e8471` — contrast ratio 3.28:1 against `--surface-canvas` (`#f6f1e7`). Fails WCAG 1.4.3 for body text (requires ≥ 4.5:1); only passed AA-large. Bumped to `#756c5c` — 4.60:1, minimal lightness shift, visually still a "tertiary" tone. Dark-theme `--content-tertiary` was already 7.64:1 and untouched. | high | fixed | `pwa/src/design/tokens.css` (comment inline; semantic tier only). Contrast math captured below. |
| `OfflineBanner` timestamp rendered `--feedback-warning-fg` at `opacity: 0.75`, blending to `#a57d49` on the warning background — 3.03:1 (AA fail at 12px). Removed the opacity so the full-strength warning-fg (4.79:1) is used. | high | fixed | `pwa/src/components/OfflineBanner.module.css` (`.timestamp`, comment inline) |
| Added a global `:focus-visible` outline rule to `global.css` covering `a, button, input, select, textarea, summary, [role="button"], [tabindex]`. Uses `--border-focus` (`#b8793a`, 3.20:1 against canvas — meets WCAG 1.4.11 non-text contrast). Component-level overrides are preserved. | medium | fixed | `pwa/src/styles/global.css` (comment inline) |

**Contrast math** (sRGB, L\* relative luminance):

| pair | before | after | WCAG |
| --- | --- | --- | --- |
| `--content-tertiary` on `--surface-canvas` (light) | 3.28:1 | 4.60:1 | AA body ✓ |
| OfflineBanner timestamp (warning-fg @ 0.75 on warning-bg) | 3.03:1 | 4.79:1 | AA body ✓ |
| `--border-focus` on `--surface-canvas` (light, for focus ring) | 3.20:1 | 3.20:1 | 1.4.11 non-text ✓ |

### Static checks (CI-enforced)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Added `pwa/scripts/check-icon-only-a11y.mjs` — a Node-only pre-build step that regex-scans every `.tsx` under `pwa/src/` for `<button>`, `<a>`, and `role="button"|link"` elements whose only children are `<svg>` or `<img>`, and fails CI if any lack an accessible name (`aria-label`, `aria-labelledby`, `title`, or visible text). Verified against a planted offender. | — | fixed | `pwa/scripts/check-icon-only-a11y.mjs`, `.github/workflows/pwa-ci.yml` (step "Icon-only a11y check"), `pwa/package.json` (`check:a11y-icons` script). Current codebase passes with exit 0. |
| OfflineBanner already wraps its inline warning SVG with `aria-hidden="true"` (it's decorative; the banner text conveys the meaning). Verified during the audit — no change needed. | — | n/a | `pwa/src/components/OfflineBanner.tsx` (`<span className={styles.icon} aria-hidden="true">`) |

### Test coverage

| AC | spec | result |
| --- | --- | --- |
| `ac_60600d12` | `pwa/e2e/a11y-axe.spec.ts` — axe-core/playwright over SignIn, Dashboard, Settings, WCAG 2.1 A + AA tags | 3/3 passing, 0 violations |
| `ac_ecbfba33` | `pwa/e2e/a11y-keyboard.spec.ts` — SignIn → Dashboard → Add Expense → Settings → SignOut using only Tab/Shift+Tab/Enter/Escape (no `.click()`, no `.focus()`) | 2/2 passing |
| `ac_dd8fb76f` | `pwa/scripts/check-icon-only-a11y.mjs` + CI step | passes locally; CI wired |
| `ac_c3e08b72` | `pwa/e2e/a11y-focus.spec.ts` — reads `getComputedStyle().outline` on Tab-focused elements, captures pixel snapshots as human-review evidence | 2/2 passing |

### Known pre-existing failure (NOT introduced by this PR)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| `pwa/e2e/offline.spec.ts` — `ac_dbf778b5 + ac_02aba6ad: caches app shell…` flakes in dev-server mode: the `offline-banner` isn't rendered after `page.reload()` under the Vite dev SW no-op. Reproduces on the pre-audit baseline (stashed, re-run, same failure). Out of scope for this ticket (owned by story_tsaqxlhg). | — | deferred (pre-existing) | reproduced during audit; reported to planner |

## Android Findings

_Owned by the parallel android-dev agent. This section is intentionally
left empty on this half of the PR — their changes will land in the same
branch and this file will be merged, not overwritten._
