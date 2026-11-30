# Design Specification

> Spec `ds_idp9uapb` · derived from PRD `prd_spendly1`
> Quality: **approved** · Approved: **yes**

## Information architecture
- **Onboarding** (`grp_onboard1`)
  - Pre-auth surfaces: splash, sign in, sign up, forgot password. Not a persistent nav destination once authenticated.
  - `scr_splash01` Splash
  - `scr_signin01` Sign In
  - `scr_signup01` Sign Up
  - `scr_forgot01` Forgot Password
- **Dashboard** (`grp_dashbrd1`)
  - Default landing after sign-in. Monthly total, per-category breakdown, FAB to quick-add. The signature count-up lives here.
  - `scr_dashbrd1` Dashboard
- **Expenses** (`grp_expense1`)
  - All expense entries, grouped by day. Entry point for add / edit / delete flows.
  - `scr_addexpn1` Add Expense
  - `scr_explist1` Expense List
  - `scr_editexp1` Edit Expense
- **Settings** (`grp_setting1`)
  - Preferences and category management. Currency display, category list, sign-out.
  - `scr_catlist1` Categories
  - `scr_settng01` Settings
  - `scr_crncy001` Currency

## Navigation
- Shell: **tabbed_mobile**
- Primary: Dashboard → `scr_dashbrd1`
- Primary: Expenses → `scr_explist1`
- Primary: Settings → `scr_settng01`
- Secondary: Categories → `scr_catlist1`

## Screens
### Splash (`scr_splash01`)
- Purpose: Brand moment on cold launch. Reads auth state and routes to Dashboard or Sign In.
- Route: /
- Tickets: `story_dwqp5ut5` (Splash Screen), `story_yagqao1v` (Android App Shell)
- States: default, loading, error
- A11y: aria-busy=true on the root while probing. Brand mark has aria-label='Spendly'. Error retry Button is the sole focusable element in error state. Reduced-motion: skip the 400ms spinner delay.

### Sign In (`scr_signin01`)
- Purpose: Return user signs in with email and password. Routes to Dashboard on success.
- Route: /sign-in
- Tickets: `story_non0uvms` (Login)
- States: default, loading, validation_failed, error
- A11y: Tab order: email, password, Sign in, Forgot password, Create account. Password input exposes a show/hide toggle with aria-pressed. Error rows use aria-live=polite. Autofocus the email Input on first render.

### Sign Up (`scr_signup01`)
- Purpose: New user registers with email, password, and a starting display currency. Routes to Dashboard on success.
- Route: /sign-up
- Tickets: `story_7guado3o` (Register)
- States: default, loading, validation_failed, error
- A11y: Password field honours autocomplete=new-password. Currency Select is keyboard-navigable with type-ahead. Form-level error summary appears above the submit Button for screen readers when multiple fields fail.

### Forgot Password (`scr_forgot01`)
- Purpose: User requests a password-reset email. Confirms submission in-place rather than routing away.
- Route: /forgot-password
- Tickets: `story_p4b1b5ui` (Forgot Password)
- States: default, loading, success, validation_failed, error
- A11y: On success, move focus to the confirmation heading and announce via aria-live=polite. The 'Back to sign in' Link remains the last tab stop in every state.

### Dashboard (`scr_dashbrd1`)
- Purpose: Default landing after auth. Surfaces the month-to-date total, per-category breakdown, and a FAB for quick-add. The signature count-up animates here.
- Route: /
- Tickets: `story_6opymdgd` (Home Dashboard), `story_qpqqn1dd` (Quick-Add Expense FAB), `story_yagqao1v` (Android App Shell), `story_tsaqxlhg` (PWA Service Worker / Offline), `story_upagmqzt` (Design System Foundation)
- States: default, loading, empty, error, offline
- A11y: AmountDisplay for the running total carries aria-live=polite so the count-up tick is announced once per settle, not per digit. Count-up respects prefers-reduced-motion by snapping to the final value. Section header 'By category' uses role=heading level=2. FAB has aria-label='Add expense'. BottomNavigation items expose aria-current=page.

### Add Expense (`scr_addexpn1`)
- Purpose: Add a new expense (amount, category, date, optional note). Bottom sheet on mobile, centered modal on PWA desktop.
- Route: /expenses/new
- Tickets: `story_rbddpdry` (Add Expense Form), `story_qpqqn1dd` (Quick-Add Expense FAB)
- States: default, loading, success, validation_failed, error
- A11y: On open, focus moves to the CurrencyInput. Escape closes the sheet (asks confirm if dirty). Close IconButton has aria-label='Close'. The sheet traps focus and restores focus to the FAB on dismiss. aria-labelledby on the sheet points to the hidden heading 'Add expense'.

### Expense List (`scr_explist1`)
- Purpose: All expenses in date-descending order, grouped by day. Entry point to edit any single expense.
- Route: /expenses
- Tickets: `story_z8y8qkax` (Expense List), `story_yagqao1v` (Android App Shell)
- States: default, loading, empty, error
- A11y: Day headings use role=heading level=2. ListItem rows are role=button with aria-label composed as '[category], [amount], [date], [note preview]'. Virtualised list exposes aria-rowcount for screen readers. FAB aria-label='Add expense'.

### Edit Expense (`scr_editexp1`)
- Purpose: Edit an existing expense or delete it. Opens in the same sheet / modal pattern as Add Expense, pre-populated.
- Route: /expenses/:id
- Tickets: `story_7wm1qheo` (Edit Expense Form), `story_7mph7wlv` (Delete Expense)
- States: default, loading, validation_failed, success, error, selected
- A11y: On confirm-delete, ConfirmSheet traps focus on Cancel first (destructive-safe default). After delete, focus returns to the Expense List row's prior index (or the day heading if the group emptied). Delete Button has aria-describedby pointing at a visually-hidden helper 'Permanently removes this expense.'

### Categories (`scr_catlist1`)
- Purpose: View, add, rename, and delete custom expense categories. Reachable from Settings as a secondary destination.
- Route: /settings/categories
- Tickets: `story_khqdkjl3` (Category List), `story_obasmg5q` (Add Category), `story_ynhxm2dd` (Rename Category), `story_x5wq35of` (Delete Category)
- States: default, loading, empty, error, selected, selected, selected
- A11y: Each row is role=listitem; the overflow IconButton has aria-haspopup=menu. The add/rename Dialog uses aria-labelledby=heading and aria-describedby=inline-error when invalid. ConfirmSheet default focus on Cancel. Announce category add / rename / delete via aria-live=polite ('Added groceries.', 'Renamed groceries to food.', 'Deleted groceries.').

### Settings (`scr_settng01`)
- Purpose: User preferences: currency display, category management entry point, sign out. Shows the signed-in email as a quiet header.
- Route: /settings
- Tickets: `story_pvoh8sxr` (Settings Screen), `story_xeb1e5fg` (Logout), `story_f5ciyw89` (Currency Display Setting)
- States: default, loading, error, selected
- A11y: SettingsRow is role=link when it navigates and role=button when it opens a dialog. Avatar carries aria-label with the full email. Sign-out ConfirmSheet traps focus on Cancel. After sign-out, announce 'Signed out.' on the Sign In screen via aria-live=polite.

### Currency (`scr_crncy001`)
- Purpose: Pick the display currency. Opens from Settings. Full-screen list on mobile, centered Dialog on PWA desktop.
- Route: /settings/currency
- Tickets: `story_f5ciyw89` (Currency Display Setting)
- States: default, loading, error, focused
- A11y: Radios form a single radiogroup; up / down arrow moves selection, Enter commits. SearchField aria-label='Search currencies'. On commit, focus returns to the Currency SettingsRow on the previous screen.

## Interactions
- (`int_spla2sin`) navigate `scr_splash01`/st_x0000000 → `scr_signin01`/st_x0000003 on *Auth probe resolved: no session. Cross-fade over duration-standard with easing-standard.*
- (`int_spla2das`) navigate `scr_splash01`/st_x0000000 → `scr_dashbrd1`/st_dashload on *Auth probe resolved: valid session. Cross-fade over duration-standard with easing-standard.*
- (`int_sin2dash`) submit `scr_signin01`/st_x0000004 → `scr_dashbrd1`/st_dashload on *Credentials accepted. Forward slide over duration-standard with easing-standard.*
- (`int_sin2sup1`) navigate `scr_signin01`/st_x0000003 → `scr_signup01`/st_x0000007 on *User tapped Create an account Link.*
- (`int_sin2frg1`) navigate `scr_signin01`/st_x0000003 → `scr_forgot01`/st_frgtdef1 on *User tapped Forgot password Link.*
- (`int_sup2dash`) submit `scr_signup01`/st_x0000008 → `scr_dashbrd1`/st_dashload on *Registration accepted. Forward slide over duration-standard with easing-standard.*
- (`int_frg2sin1`) navigate `scr_forgot01`/st_frgtsucc → `scr_signin01`/st_x0000003 on *User tapped Back to sign in Link. Backward slide.*
- (`int_das2add1`) open_sheet `scr_dashbrd1`/st_dashdef1 → `scr_addexpn1`/st_addedef1 on *User tapped FAB (role=quick-add). Sheet rises on mobile over duration-standard, scales in on PWA desktop over duration-standard with easing-standard.*
- (`int_add2das1`) submit `scr_addexpn1`/st_addeload → `scr_dashbrd1`/st_dashdef1 on *Save succeeded. Sheet dismisses, then the Dashboard total runs the signature count-up: AmountDisplay digit-by-digit tick from the previous total to the new total over duration-signature with easing-emphasis. Count-up respects prefers-reduced-motion by snapping to the final value.*
- (`int_das2exp1`) navigate `scr_dashbrd1`/st_dashdef1 → `scr_explist1`/st_x0000011 on *User tapped Expenses tab in BottomNavigation. Cross-fade over duration-fast.*
- (`int_das2set1`) navigate `scr_dashbrd1`/st_dashdef1 → `scr_settng01`/st_settdef1 on *User tapped Settings tab in BottomNavigation or settings IconButton in TopAppBar. Cross-fade over duration-fast.*
- (`int_exp2edit`) navigate `scr_explist1`/st_x0000011 → `scr_editexp1`/st_editload on *User tapped a ListItem row. Forward slide over duration-standard; on PWA desktop, open as a centered Dialog instead.*
- (`int_exp2add1`) open_sheet `scr_explist1`/st_x0000011 → `scr_addexpn1`/st_addedef1 on *User tapped FAB on Expense List.*
- (`int_edt2exp1`) submit `scr_editexp1`/st_editload → `scr_explist1`/st_x0000011 on *Save succeeded. Sheet dismisses; Toast 'Updated.' appears above the Expense List.*
- (`int_edt2dcnf`) open_sheet `scr_editexp1`/st_editdef1 → `scr_editexp1`/st_editconf on *User tapped Delete expense Button. ConfirmSheet rises over duration-standard.*
- (`int_edt2dels`) submit `scr_editexp1`/st_editconf → `scr_explist1`/st_x0000011 on *User confirmed delete. ConfirmSheet dismisses; Toast 'Deleted.' appears on the Expense List.*
- (`int_set2cat1`) navigate `scr_settng01`/st_settdef1 → `scr_catlist1`/st_catldef1 on *User tapped Categories SettingsRow. Forward slide.*
- (`int_set2crn1`) navigate `scr_settng01`/st_settdef1 → `scr_crncy001`/st_crncdef1 on *User tapped Currency SettingsRow. Forward slide on mobile; centered Dialog on PWA desktop.*
- (`int_crn2set1`) submit `scr_crncy001`/st_crncdef1 → `scr_settng01`/st_settdef1 on *User tapped a currency Radio. Backward slide; Toast 'Currency updated.' appears on Settings.*
- (`int_cat2addd`) open_dialog `scr_catlist1`/st_catldef1 → `scr_catlist1`/st_catladd1 on *User tapped Add category Button. Dialog fades in over duration-fast with easing-standard.*
- (`int_cat2rend`) open_dialog `scr_catlist1`/st_catldef1 → `scr_catlist1`/st_catlren1 on *User tapped Rename in a row's overflow menu.*
- (`int_cat2dels`) open_sheet `scr_catlist1`/st_catldef1 → `scr_catlist1`/st_catldel1 on *User tapped Delete in a row's overflow menu. ConfirmSheet rises.*
- (`int_set2oout`) open_sheet `scr_settng01`/st_settdef1 → `scr_settng01`/st_settout1 on *User tapped Sign out Button. ConfirmSheet rises.*
- (`int_set2sin1`) submit `scr_settng01`/st_settout1 → `scr_signin01`/st_x0000003 on *User confirmed sign-out. Session cleared; cross-fade over duration-standard. aria-live announces 'Signed out.' on Sign In.*
- (`int_dashcnup`) trigger `scr_dashbrd1`/st_dashdef1 → — on *Signature moment — running-total count-up. AmountDisplay in the DashboardSummaryCard ticks digit-by-digit from the previous persisted total to the newly fetched or newly saved total over duration-signature (320ms) with easing-emphasis (cubic-bezier(0.22, 1, 0.36, 1)). Announced once via aria-live=polite on settle. Reduced-motion snaps to the final value instantly.*

## Responsive breakpoints
- **mobile** (`bp_2gm3ysfz`) — 0+..599 px, frame 375px (mobile)
- **tablet** (`bp_l9icvvdh`) — 600+..1023 px, frame 768px (tablet)
- **desktop** (`bp_i0vzlhja`) — 1024+ px, frame 1440px (desktop)

## Accessibility
- WCAG target: **AA**
- Min contrast ratio: 4.5
- Keyboard navigable: yes
- Focus indicator required: yes

## Quality checks
- ✅ IA has ≥ 1 top-level group
- ✅ Spec has ≥ 1 screen
- ✅ Every screen links to a defined IA group
- ✅ Every screen references ≥ 1 ticket
- ✅ Every ticket_ref resolves to a canonical ticket
- ✅ Every feature/story ticket has at least one screen
- ✅ Every screen has a default state
- ✅ Spec has ≥ 1 responsive breakpoint
- ✅ Every interaction references existing screens and states
- ✅ Accessibility target is explicit
