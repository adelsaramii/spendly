# PR #59 — Review fix pass (2026-11-30)

Addresses the merged verdicts from the first review round
(`request_changes` from both `code-quality-reviewer` and `security-reviewer`).

## Security fixes

| Finding | CWE | Severity | Fix | Verification |
|---------|-----|----------|-----|--------------|
| No rate limiting on `/auth/**` | CWE-307 | **critical** | New `AuthRateLimiter` (sliding-window, in-memory) wired into every public endpoint via `AuthController`. 429 + `Retry-After` on exhaust. | `AuthRateLimiterTest` (4 tests) + full `AuthControllerIntegrationTest` (12 tests) remains green under the new quotas |
| `application-test.yml` on main classpath | CWE-798 | major | Moved to `backend/src/test/resources/application-test.yml`. Not packaged in the production JAR. | Spring Boot test classpath picks it up automatically for `@SpringBootTest`; integration tests still green |
| Placeholder JWT secrets have no startup guard | CWE-1188 | major | `JwtService` constructor now injects `Environment` and refuses to start when either secret begins with `dev-only-` outside the `dev`/`test` profiles. | Verified by compilation + `AuthControllerIntegrationTest` continuing to boot under `test` profile |
| Refresh token in plaintext DataStore on Android | CWE-522 | major | Replaced `DataStoreAuthTokenStore` with `EncryptedSharedPreferencesAuthTokenStore` (AES-GCM, Keystore-rooted master key). Backup / cloud-restore / device-transfer exclusions updated to point at the new `shared_prefs/spendly_auth_secure.xml` file. `allowBackup="false"` was already in place. | `./gradlew.bat :app:testDebugUnitTest` → 284/284 green |
| `forgot-password` INFO log leaks `emailExists` + prefix | CWE-532 | minor | Dropped both fields from the log; now emits `"forgot-password received"` only. | Verified by grep — no `emailExists` references remain; integration test still green |

## Code-quality fixes

| Finding | Severity | Fix | Verification |
|---------|----------|-----|--------------|
| `AuthProvider` persisted the access token to localStorage, contradicting the stated "memory-only" threat model | major | Removed `writeAuthToken(...)` call from `applyTokens`. Import dropped. | `AuthProvider.test.tsx` (4 tests) + `SplashScreen.test.tsx` (4 tests) green |
| `TokenAuthenticatorTest` used `assertNotNull(sessionEvents.invalidations)` — vacuous because the Flow reference is never null | major | Switched to Turbine `sessionEvents.invalidations.test { awaitItem() }` to assert a real emission. Dead `KEEP_REFRESH_RESPONSE` marker removed. | `./gradlew.bat :app:testDebugUnitTest` → 284/284 green |
| `SplashScreen` probed the wrong storage key | minor | Now reads `REFRESH_TOKEN_STORAGE_KEY` (`spendly:auth:refresh`), matching the only key `AuthProvider` writes. | `SplashScreen.test.tsx` fixture updated; 28/28 vitest green |

## Test totals after fix pass

- **Backend**: `./mvnw -B verify` → 36/36 green (32 integration + 4 new `AuthRateLimiterTest`)
- **Android**: `./gradlew.bat :app:testDebugUnitTest` → 284/284 green
- **PWA**: `npm test -- --run` → 28/28 green

## Remaining tradeoffs (acknowledged)

- The rate limiter is per-process. A horizontally-scaled deployment allows `N * limit` aggregate attempts across instances. Follow-up ticket for a Redis-backed counter when multi-instance deploy lands.
- PWA refresh-token-in-localStorage (CWE-79) remains the documented accepted risk for an SPA without httpOnly cookie plumbing. Mitigated by rotation on every use + memory-only access token.
