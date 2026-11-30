# Design Language

> Language `dl_geme8tuf` · derived from PRD `prd_spendly1`
> Quality: **approved** · Approved: **yes**

## Intent
- **Purpose:** A quiet, personal place to log everyday spending and see — at a glance — where the month is going. One hand, one tap, one number that actually tells you something. The product carries month-to-date totals and per-category breakdowns across devices without demanding ceremony.
- **Audience:** Individuals who want a fast, low-friction way to log and review their own expenses on their phone or installed PWA. Not accountants, not couples sharing a budget, not power-users escaping YNAB — just someone who wants to know what they spent this month without feeling like they walked into a bank dashboard. Likely coming from a notes app, a spreadsheet, or nothing at all.
- **Tone:** warm, confident, grounded
- **Differentiator:** A warm, consumer-finance feel — the texture of a well-made leather wallet, not the chrome of a bank dashboard. Restraint over flourish: nothing shouts, confidence shows up in the type and the quiet of the page.
- **Anti-patterns:**
  - No navy-blue + white bank-dashboard palette
  - No 'big number on a card' hero metric
  - No gradient-washed metric tiles
  - No corporate stock-photo empty states
  - Not another Stripe/Linear clone — warmer, more human

## Visual direction
- **Mood:** A calm wallet — warm light, soft edges, weightless motion. Feels like opening a well-made leather wallet. Warm paper-ish neutrals, soft shadows, type that breathes. Nothing shouts. Confidence through restraint. The page should read like a quiet room with good light, not a trading terminal.
- **Density:** balanced
- **Formality:** neutral

### Precedents
- **Monzo** ([link](https://monzo.com)) — Big-type balances and friendly coral accents. Consumer-first, rejects enterprise sterility. We borrow the typographic confidence and the refusal to look like a bank, but we trade the coral for something more grounded.
- **Copilot** ([link](https://copilot.money)) — Expressive category colors and card-based month view. Human, warm, personal-finance-native. We borrow the category-color discipline and the sense that money data can feel soft, not clinical.
- **Lex.page** ([link](https://lex.page)) — Warm paper-toned background, generous margins, restrained serif/sans pairing. Proves a tool can feel like well-made stationery rather than a dashboard — the exact 'calm wallet' adjacency we want for a surface people open daily.

## Typography
- **Display:** Fraunces — A contemporary serif with warmth in its curves and optical-size variance — settles into totals and section headers without feeling bookish. Carries the 'confidence through restraint' line: you look at a Fraunces 32px total and it feels considered, not loud. Chosen over Tiempos/GT Super because it is open-source (ships with the PWA at no licensing cost) and its optical sizes range from editorial display down to tight UI — one family covers the whole display scale.
- **Body:** Söhne — A warm neo-grotesk with a slightly open aperture and humanist weight — the sans equivalent of good lamp light. Reads as 'calm, legible, friendly' at 14-16px in expense rows and form fields. Deliberately not Inter — Inter is the AI-default and would flatten the 'warm wallet' feel; Söhne gives the body the same grounded warmth Fraunces gives the display, pairing a contemporary serif with a contemporary warm sans rather than any default pairing.
- **Philosophy:** Two families, clearly distinct roles. Fraunces owns totals, category names, and month headers — the moments that deserve weight. Söhne owns everything else: amounts in rows, labels, buttons, body copy. Restrained scale — four sizes carry 95% of the UI (12 / 14 / 16 / 32). Generous line-height on body (1.55), tighter on display (1.15). Tabular numerals on every amount so columns of expenses align cleanly without any monospace tell. No ALL-CAPS labels, no tracked-out eyebrows, no decorative italics — the typography IS the ornament.
- **Scale:** moderate

## Color
- **Palette philosophy:** Warm paper-ish neutrals carry 95% of the surface, with one restrained warm accent — burnished amber — for brand moments, primary actions, and the running total. Category colors are a separate, muted palette (ochre, moss, dusty rose, slate-blue, warm clay, pale olive) — expressive like Copilot but desaturated so no single category shouts louder than the amount next to it. Explicitly not: navy + white, cream + terracotta (the Claude-trained default), gradient tiles.
- **Primary hue:** #B8793A
- **Temperature:** warm
- **Saturation:** muted
- **Dark mode:** yes
- **Contrast target:** WCAG_AA

## Motion
- **Character:** subtle
- **Speed:** natural
- **Signature moment:** When an expense is saved, the month's running total on the Dashboard ticks up to its new value — digit-by-digit count-up over 320ms with a cubic-bezier(0.22, 1, 0.36, 1) ease, rolling the amount like a wallet counting itself. One orchestrated moment; everywhere else, motion stays at 200ms fade/slide and answers user action only.

## Shape
- **Corner radius:** soft
- **Elevation:** layered
- **Border style:** hairline

## Open questions
- (`oql_a1f3c8b2`, low) Should category color chips in the per-category breakdown use the full six-color muted palette from day one, or ship with a smaller four-color set and let the user pick per category? Full set makes the dashboard read richer out of the box; smaller set defers color authorship to the user and keeps the first-launch screen quieter.
  - Default if unresolved: Ship the full six-color muted palette and auto-assign category colors round-robin on creation; let the user override per category in Settings later.

## Quality checks
- ✅ Purpose is articulated (≥ 20 chars)
- ✅ Audience is described (≥ 20 chars)
- ✅ Tone has 2-5 adjectives
- ✅ Differentiator is named (≥ 20 chars)
- ✅ At least 2 precedents with name + why
- ✅ Mood paragraph is concrete (≥ 30 chars)
- ✅ Display + body fonts chosen with rationale and philosophy
- ✅ Color philosophy + primary hue direction set
- ✅ Motion character + speed chosen
- ✅ No high-severity open questions
