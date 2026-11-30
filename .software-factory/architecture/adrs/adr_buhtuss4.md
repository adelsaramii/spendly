# ADR-006: Android client: Kotlin + Jetpack Compose with MVVM

> `adr_buhtuss4` · Status: **accepted** · Authority: human_decided · Owner: tech-lead

## Context
The PRD specifies a native Android app (not cross-platform). It consumes the Spring REST API and renders the Figma design on-device. We need to pick the UI toolkit (Compose vs the legacy XML view system), the architecture pattern (MVVM / MVI / UDF), and the networking + persistence libs. No offline-first for v1 — local persistence is only for user session + cached last-fetched data, not sync-pending writes.

## Decision
Build the app in Kotlin 2.x targeting Android 8.0+ (API 26). UI layer: Jetpack Compose with Material 3 theming mapped to the Figma design tokens. Architecture: MVVM with a single-activity, Navigation Compose–routed shell and ViewModel per screen. Networking: Retrofit 2 + OkHttp 4 + kotlinx.serialization (Jackson converter) for the Spring REST API. Local storage: DataStore (Preferences) for the auth tokens and lightweight settings; no Room / SQLite in v1 (server is source of truth). Dependency injection: Hilt. Concurrency: Kotlin Coroutines + Flow. Image loading: not needed in v1 (no user avatars). Unit tests: JUnit 4 + MockK. UI tests: Compose UI Test.

### Rationale
Compose is the modern Android UI standard and the direction Google is pushing all new development. XML views are legacy; starting a new app on XML in 2026 is lighting money on fire for nothing. MVVM with ViewModel + StateFlow is the pattern Compose assumes; MVI is overkill for a 10-screen app. Retrofit + OkHttp is the universal Android networking baseline, with kotlinx.serialization providing fast, reflection-free JSON parsing that pairs with Kotlin's type system. Hilt removes DI boilerplate that Dagger alone would require. We deliberately skip Room — the PRD says 'no offline-first required for v1', so we do not need a local relational store. The only persistence need is auth tokens + user prefs, which DataStore handles in 20 lines.

## Alternatives considered
- ★ **Kotlin + Jetpack Compose + MVVM + Retrofit + Hilt**
  - Chosen. Single-activity, Navigation Compose, ViewModel-per-screen, DataStore for session.
  - + Compose is the paved path; Google invests there, docs are current
  - + Design tokens → Material 3 color + typography maps cleanly from the Figma export
  - + Retrofit + OkHttp + kotlinx.serialization is the standard Android REST stack — no novel decisions
  - + DataStore + no Room = minimal persistence surface for a server-authoritative v1
  - - Compose performance tuning (recomposition scope) is a real skill — a junior could ship a slow screen
  - - No offline reads means every screen waits on the network on cold start — acceptable per PRD
-   **Kotlin + XML Views + MVVM**
  - Legacy Android view system with LiveData / ViewBinding.
  - + Older docs are more plentiful
  - + Tools like LayoutInspector have more mature history
  - - Google is funnelling investment to Compose; XML will slowly rot
  - - Design-system-to-code mapping from Figma targets Compose first
  - - No one wants to onboard onto XML in 2026
-   **Cross-platform (React Native or Flutter)**
  - Share UI code between the PWA and Android.
  - + One codebase for Android + iOS (and sometimes web)
  - + Faster to ship a second mobile platform
  - - PRD explicitly says 'native Android', not cross-platform
  - - Adds a bridge layer (JS / Dart) that a native Kotlin + Compose app does not have
  - - Platform conventions (back-stack, haptics, system nav) are always slightly off

## Consequences
- Positive: Modern, documented, well-tooled stack with Google's full weight behind it
- Positive: Design tokens round-trip cleanly from Figma to Material 3 theme
- Positive: Minimal surface area (no Room, no offline-sync layer) keeps v1 shippable
- Negative: Compose expertise is still less common than XML — hiring filter
- Negative: Cold-start screens show a loading state until the API responds; mitigated by skeletons and React-Query-equivalent caching in the HTTP layer

## Trade-offs
Chose the Google-blessed modern stack over cross-platform shortcuts. A React Native build would share more code with the PWA; we trade that for platform fidelity and the PRD's explicit 'native' requirement.

## Related catalog entries
- `mobile-android-compose`
