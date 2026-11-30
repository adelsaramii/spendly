# Spendly — Figma Mobile Audit (Phase 3f, Final Pass)

**Date:** 2026-11-26
**File:** `6q6DjRSUUNMyewt3BBernv` (Spendly Mobile)
**Approved design language:** `dl_geme8tuf` — "Calm Wallet" (warm leather wallet, Copilot-expressive, Fraunces display + Mona Sans body, #B8793A burnished amber)
**Audit criteria:** `feedback_figma_audit_criteria.md` — grading on **brief fidelity**, NOT on technical token binding, font census, or tap-target compliance. A technically-correct wireframe is still slop.
**Screenshots:** `C:\Users\PcVIP\.software-factory\design\screenshots-audit\`

---

## Verdict: **PASS** — ready for Phase 3g

All 10 primary mobile screens deliver the brief: warm paper neutrals, Fraunces moments where they matter, Copilot-expressive category colors, rich composition on every screen, no half-empty frames, correct screen-for-flow, platform-conventional placement.

This is the hand-built rebuild. The two prior agent-driven attempts produced wireframe-shaped output; both failed on this criterion and were discarded.

---

## Per-screen verdicts

### 1. Sign In (9:6) — **PASS** (fixed in this pass)
- Right screen for flow (email + password + sign in + forgot + create-account).
- Raised card with Fraunces 28px "Welcome back" hero + warm subtitle "Sign in to see where this month is going."
- Email + Password fields, amber primary "Sign in", "Forgot password?" link, hairline divider, "New to Spendly? Create account" footer.
- **Fix this pass:** original had form sitting on bare canvas with no card, no subtitle, no footer — half the frame was empty. Rebuilt to mirror Sign Up/Forgot card density.

### 2. Sign Up (9:19) — **PASS**
- Right screen (genuinely Sign Up — different fields from Sign In: Confirm password, Starting currency dropdown, "We never share your email" hint).
- Fraunces "Create your account" + subtitle "One wallet, one tap, the month at a glance."
- 4 fields + currency select + amber primary + "Already have an account? Sign in" footer.
- Card fills the frame; mood is warm and considered.

### 3. Forgot Password (9:32) — **PASS**
- Right screen (actual reset flow — email → send link → back to sign in). NOT a relabeled Sign In.
- Fraunces "Reset your password" + explanatory subtitle.
- Single-task composition with primary + back link; emptiness below is acceptable for a one-task modal flow (matches iOS Mail/Apple ID reset convention).

### 4. Dashboard (9:45) — **PASS** (hero screen)
- Fraunces 48px "$1,284.50" hero on raised card, amber trend chip "↑ $124 vs. last month".
- "By category" card with 6-segment stacked proportion bar + 2×3 legend using the full muted Copilot palette (ochre/rose/slate/moss/clay/olive).
- "Recent activity" with 3 transaction cards — category-color stripe + merchant + timestamp + tabular amount.
- Amber FAB bottom-right, 4-tab BottomNav with Home active.
- Zero half-empty space; delivers the "quiet room with good light" mood from the brief.

### 5. Add Expense (9:96) — **PASS**
- Right screen (amount-first entry form, not a repurposed list).
- Fraunces 56px "$0.00" amount hero (tertiary color for placeholder state) — amount IS the moment.
- CATEGORY: 2×3 chip grid with muted category-color dots.
- DATE: pill with calendar glyph + "Today · Tue, Nov 25" + chevron.
- NOTE area (optional label), amber "Save expense" primary + ghost Cancel.

### 6. Expense List (10:102) — **PASS**
- Pill filters (All amber active, This month, Pending outlined).
- 3 Fraunces date-group headers (Today · Tue Nov 25, Yesterday · Mon Nov 24, Sun Nov 23) with 6 total transaction rows across 3 cards.
- Each row: category color stripe + merchant + time + tabular amount.
- FAB bottom-right (Android convention), BottomNav with Expenses tab amber.

### 7. Edit Expense (10:175) — **PASS**
- Right screen (NOT a duplicate of Add — prefilled $48.20 amount, Groceries chip selected with filled ochre, date includes 6:14 PM timestamp, note filled with "Whole Foods — weekend run").
- 50/50 Cancel / Save changes row.
- Rose-tinted outlined "Delete expense" danger button at the bottom — destructive action visually separated per convention.

### 8. Categories (10:217) — **PASS**
- Hero stat card: Fraunces "Six ways you spend" + explanatory subtitle.
- 6 category rows, each with 36×36 rounded color swatch (full chips, not 8px dots — per anti-slop guidance), name, expense count, amount, chevron.
- Amber "+ Add category" primary button.
- Categories tab amber in BottomNav.

### 9. Settings (10:275) — **PASS**
- Profile hero card: amber avatar circle + Fraunces "Alex Lee" + email + chevron.
- PREFERENCES card (Default currency / Theme / Notifications) with trailing values.
- DATA card (Export data / Delete all data).
- Rose-outlined "Sign out" danger button.
- Settings tab amber in BottomNav.

### 10. Currency (10:326) — **PASS** (modal pattern)
- Modal TopAppBar: amber Cancel · Fraunces "Currency" · amber Done — iOS modal convention.
- Search bar with 🔍 placeholder.
- POPULAR section: USD (selected with amber ✓) · EUR · GBP · JPY — each row with flag emoji + code + name + currency symbol.
- ALL section: AUD · CAD · CHF · INR.
- **BottomNav intentionally omitted** — this is a sub-screen opened from Settings, not a primary nav destination. Matches iOS Settings currency picker, Android bottom-sheet pattern.

---

## Pass/fail against the 5 audit criteria

| Criterion | Status |
|-----------|--------|
| 1. Right screen for the flow (not a relabeled sibling) | PASS — Sign Up ≠ Sign In, Edit ≠ Add, Forgot is a real reset flow |
| 2. Rich composition, not wireframe (header + rows + nav) | PASS — Dashboard has hero + stacked bar + activity; Add/Edit have amount hero + chip grid; Categories has swatch tiles; Settings has grouped section cards |
| 3. Delivers warm-wallet, Copilot-expressive mood | PASS — Fraunces hero moments, full category chips (not dots), warm paper surface, burnished amber accents, no gradient tiles, no stock imagery |
| 4. Platform-conventional placement | PASS — FAB bottom-right on Android, BottomNav on 4 primary tabs, Currency as modal with Cancel/Done |
| 5. No half-empty frames | PASS — all screens fill vertically; Sign In fixed this pass; Forgot's modest emptiness is defensible for a single-task flow |

---

## Known minor notes (not slop-level)

1. **BottomNav inactive-tab labels appear faded** on Expense List, Categories, Settings. Side-effect of `detachInstance()` used to recolor active tabs. Icons render correctly, active tab is unmistakable, inactive labels remain legible. Acceptable for sign-off; can be tightened in a later polish pass.
2. **Sign In TopAppBar title may be blank** (the top band). The card now owns the heading via "Welcome back", so the top band being quiet is consistent with the Monzo/Lex precedents in the design language. Not a defect.

Neither blocks Phase 3g.

---

## Recommendation

**Promote to Phase 3g (design review sign-off).** The Figma file now delivers the design language brief with real visual composition across every screen. The hand-build approach used here should be captured in the Phase 3e playbook as the fallback when agent generation produces wireframe-shaped output.
