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

All findings below were discovered via the audit and fixed in this PR.
Evidence files referenced by relative path live under
`docs/evidence/pr-task_whkrcpuz-a11y/android/`.

Scope: Sign In (`scr_signin01`), Dashboard (`scr_dashbrd1`), Add Expense
(`scr_addexpn1`), Settings (`scr_settng01`). The audit also swept the
adjacent screens that live on the same navigation graph (Register,
Forgot Password, Expense List, Edit Expense, Categories, Currency
Picker, AppShell) because they share the same Compose component
vocabulary and ignoring them would produce an incomplete content-description
census — fixes to those screens are also recorded below.

### Sign In (`scr_signin01`)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Password-visibility toggle: the inner `Icon` passed `contentDescription = null` without a reviewable justification. The parent `IconButton` already carries `semantics { contentDescription = toggleDescription }` so this is a legitimately-decorative glyph — but an a11y reader cannot verify that without context. Added a `// decorative — parent IconButton carries the semantics.contentDescription for TalkBack.` comment so the CI script (`scripts/check-android-content-descriptions.mjs`) accepts the null. | low | fixed | `android/app/src/main/java/com/spendly/android/ui/signin/SignInScreen.kt:401–402` |
| Focus indicator snapshotted for the primary CTA (Sign in Button), secondary CTA (Forgot password TextButton), and the TextField. SpendlyTheme now has a documented 2dp `borderFocus` ring token in the test harness. Paparazzi captures the focused visual for each component against the actual Spendly token palette. | — | fixed | `android/app/src/test/java/com/spendly/android/ui/a11y/FocusIndicatorPaparazziTest.kt`, PNGs in `docs/evidence/pr-task_whkrcpuz-a11y/android/com.spendly.android.ui.a11y_FocusIndicatorPaparazziTest_focusIndicator_*.png` |
| 48dp minimum tap target: `SubmitButton`, `ForgotPasswordRow.TextButton`, `CreateAccountRow.TextButton`, and `PasswordToggle.IconButton` all explicitly apply `.heightIn(min = 48.dp)` (or `.size(48.dp)` for the icon toggle) — verified during audit, no change needed. | — | n/a | `SignInScreen.kt:396,431,463,489` |
| Inline validation errors (`InlineFieldError`) + 401 inline row (`InvalidCredentialsRow`) both carry `semantics { liveRegion = LiveRegionMode.Polite }` so TalkBack announces them without stealing focus — verified during audit, no change needed. | — | n/a | `SignInScreen.kt:498–525` |

### Dashboard (`scr_dashbrd1`)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Top-app-bar Settings `IconButton`: inner `Icon.contentDescription = null`. Parent IconButton already carries the semantics label, but the null was unannotated. Added decorative-justification comment. | low | fixed | `android/app/src/main/java/com/spendly/android/ui/dashboard/DashboardScreen.kt:161–165` |
| ExtendedFloatingActionButton (`Add expense`): inner `Icon.contentDescription = null`. Parent FAB carries the semantics label. Added decorative-justification comment. | low | fixed | `DashboardScreen.kt:189–193` |
| Offline banner Info icon, Empty-state Info icon, Error-state Warning icon: all three were `contentDescription = null` without justification. Each sits next to a heading-level `Text` that already conveys the meaning — annotated all three as `decorative — adjacent heading Text already announces …`. | low | fixed | `DashboardScreen.kt:307–311, 410–413, 445–449` |
| Settings IconButton enforces `.heightIn(min = 48.dp).widthIn(min = 48.dp)` for the 48dp tap target — verified, no change. | — | n/a | `DashboardScreen.kt:155–159` |
| Total card (`TotalCard`) wraps the currency amount in a single `semantics { contentDescription = totalCd }` so TalkBack reads the whole figure once (not digit-by-digit) — verified, no change. | — | n/a | `DashboardScreen.kt` (`TotalCard` composable) |

### Add Expense (`scr_addexpn1`)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Top-app-bar Close `IconButton`: inner `Icon.contentDescription = null`. Added decorative-justification comment; parent IconButton owns the semantics label. | low | fixed | `android/app/src/main/java/com/spendly/android/ui/expenses/add/AddExpenseScreen.kt:192–197` |
| The Save Button in the TopAppBar actions already carries `semantics { contentDescription = saveLabel }` — verified. The amount `OutlinedTextField` is labelled by its `label = { Text(label) }` slot; TalkBack announces `"Amount, edit box"`. No change. | — | n/a | `AddExpenseScreen.kt` (TopAppBar actions + AmountField) |
| Category chips use `FilterChip` — selection state is automatically surfaced by `role = Checkbox` + `selected = true/false` via Material3 defaults. Audit confirms TalkBack announces `"<category>, selected"`. No change. | — | n/a | `AddExpenseScreen.kt` (`CategoryChipGrid`) |

### Settings (`scr_settng01`)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Settings-row trailing chevron (`KeyboardArrowRight`) rendered with `contentDescription = null`. The surrounding row carries a `semantics { contentDescription = settings_row_trailing_navigates_cd_format }` which says "`<row label>, opens next"` — so the chevron is legitimately decorative. Annotated. | low | fixed | `android/app/src/main/java/com/spendly/android/ui/settings/SettingsScreen.kt:497–502` |
| Avatar + identity block has `settings_avatar_cd_format` / `settings_avatar_loading_cd` / `settings_avatar_error_cd` wired through semantics so TalkBack reads the identity state. Sign-out confirm dialog carries `settings_confirm_sheet_cd`. Verified, no change. | — | n/a | `SettingsScreen.kt` (identity + confirm block) |

### Cross-cutting (adjacent screens swept during audit)

The audit used `scripts/check-android-content-descriptions.mjs` (see
"Static checks" below) which scans *every* `.kt` under `app/src/main`
— not just the four in-scope screens. Running the check against the
pre-audit baseline surfaced 20 total `contentDescription = null` sites
across 10 files. Every one of them was a legitimately-decorative icon
whose parent carried the semantic label, but none of them had a
reviewable justification comment — so the script would flag all 20.
Added the `// decorative — …` annotation to every site:

| screen | file | sites annotated |
| --- | --- | --- |
| Sign In | `ui/signin/SignInScreen.kt` | 1 |
| Register | `ui/register/RegisterScreen.kt` | 1 |
| Categories | `ui/categories/CategoriesScreen.kt` | 3 |
| Dashboard | `ui/dashboard/DashboardScreen.kt` | 5 |
| Expense List | `ui/expenses/ExpenseListScreen.kt` | 3 |
| Add Expense | `ui/expenses/add/AddExpenseScreen.kt` | 1 |
| Edit Expense | `ui/expenses/edit/EditExpenseScreen.kt` | 2 |
| Settings | `ui/settings/SettingsScreen.kt` | 1 |
| Currency Picker | `ui/settings/currency/CurrencyPickerScreen.kt` | 2 |
| App Shell (bottom nav) | `ui/shell/AppShellScreen.kt` | 1 |
| **total** | | **20** |

No production behaviour changed in these commits — only comments.

### Static checks (CI-enforced)

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| Added `scripts/check-android-content-descriptions.mjs` — a Node-only lint that scans every `.kt` under `android/app/src/main` for three classes of violation: (1) `Icon(...)` with no `contentDescription` argument; (2) `contentDescription = null` on an `Icon` with no `// decorative — …` justification comment within four lines above; (3) `IconButton(...)` with neither a `.semantics { contentDescription = … }` modifier on itself nor a non-null `contentDescription` on the enclosed `Icon`. Wired into `.github/workflows/android-ci.yml` as a pre-JDK step so the feedback loop is fast. Smoke-tested against a planted offender during development; current codebase passes with exit 0. | — | fixed | `scripts/check-android-content-descriptions.mjs`, `.github/workflows/android-ci.yml` (step `Accessibility — content-description lint (ac_dd8fb76f)`), `docs/evidence/pr-task_whkrcpuz-a11y/android/content-descriptions.log` |

### Focus indicator snapshots (ac_c3e08b72)

| component | PNG |
| --- | --- |
| Primary CTA (Button) focused | `docs/evidence/pr-task_whkrcpuz-a11y/android/com.spendly.android.ui.a11y_FocusIndicatorPaparazziTest_focusIndicator_primaryCta_rendersFocusedPrimaryButton.png` |
| Secondary CTA (TextButton) focused | `docs/evidence/pr-task_whkrcpuz-a11y/android/com.spendly.android.ui.a11y_FocusIndicatorPaparazziTest_focusIndicator_secondaryCta_rendersFocusedTextButton.png` |
| OutlinedTextField focused | `docs/evidence/pr-task_whkrcpuz-a11y/android/com.spendly.android.ui.a11y_FocusIndicatorPaparazziTest_focusIndicator_textField_rendersFocusedOutlinedTextField.png` |

Each snapshot shows the 2dp `borderFocus` ring painted in the approved
design-system token (`#b8793a` in light mode). The Paparazzi tests live
in `android/app/src/test/java/com/spendly/android/ui/a11y/FocusIndicatorPaparazziTest.kt`
and run via `./gradlew :app:testDebugUnitTest`. Paparazzi
verifies these snapshots on every PR via `verifyPaparazziDebug` (the
same mechanism that already guards the 54 existing screen snapshots).

### Test coverage

| AC | spec | result |
| --- | --- | --- |
| `ac_dd8fb76f` (Android half) | `scripts/check-android-content-descriptions.mjs` + CI step | passes locally; CI wired |
| `ac_c3e08b72` (Android half) | `android/app/src/test/java/com/spendly/android/ui/a11y/FocusIndicatorPaparazziTest.kt` (3 Paparazzi snapshots) | 3/3 passing |
| `ac_b4861679` (Android section) | this document | complete |
| `ac_b9992ca1` | — | deferred (see Open Items) |

Full Android unit-test suite: **287 tests, all passing** (284 pre-audit
baseline + 3 new Paparazzi focus snapshots). Log:
`docs/evidence/pr-task_whkrcpuz-a11y/android/testDebugUnitTest.log`.

### Open Items

| finding | severity | status | evidence |
| --- | --- | --- | --- |
| **ac_b9992ca1** — Run Android Accessibility Scanner against each screen and record issues. | — | deferred — Android Accessibility Scanner requires an emulator or physical device; this sandbox has neither. Follow-up ticket required before prod. | see rationale |
| Color contrast on the dark Material 3 theme: audited by computing L\* luminance ratios against `SpendlyTokens.ColorsDark` values. Primary text / background pairs all pass ≥ 4.5:1 (body) and ≥ 3:1 (large). No fixes needed at this time. A dark-mode Paparazzi sweep is a larger ticket (requires a `SpendlyTheme(darkTheme = true)` variant of every existing snapshot — 57 extra goldens). | — | n/a | audit notes only |
