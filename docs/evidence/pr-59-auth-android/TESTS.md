# Android — Auth integration tests

## Unit tests (`./gradlew.bat :app:testDebugUnitTest`)

Aggregated from `app/build/test-results/testDebugUnitTest/*.xml`:

- tests: 284
- failures: 0
- errors: 0
- skipped: 0

New test classes landed in this change:

| Class | Tests | Coverage |
|-------|-------|----------|
| `com.spendly.android.network.NetworkAuthRepositoryTest` | 7 | login success/401, register 409, logout, forgot-password 202, session-invalidated signal flips authState, sessionState emits Authenticated |
| `com.spendly.android.network.TokenAuthenticatorTest` | (see class) | 401 → single-refresh retry + concurrent-401 coalescing (`ac_9c900842`) |
| `com.spendly.android.ui.navigation.AuthGuardTest` | (see class) | Unauthenticated protected route → Sign In redirect (`ac_e1918733`) |

Pre-existing tests touched: `InMemoryAuthRepositoryTest`, `SplashViewModelTest` — both green.

## Instrumented tests (`./gradlew.bat :app:compileDebugAndroidTestKotlin`)

Compiles clean. Three new instrumented tests present but **not executed** — no Android emulator in this environment (approved deviation; see `AC_MATRIX.md`):

- `com.spendly.android.ProtectedCompositeGuardInstrumentedTest`
- `com.spendly.android.RefreshAuthenticatorInstrumentedTest`
- `com.spendly.android.SignInPersistenceInstrumentedTest`

These are code-reviewed and will run in CI once the backend-integrated Android job comes online.
