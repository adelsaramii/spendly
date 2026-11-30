# AC matrix — task_kkibvrbo (Android slice)

| AC | Statement (abbrev.) | Status | Proof |
|----|---------------------|--------|-------|
| `ac_ded47862` | Refresh token persists to DataStore; cold-start lands on Dashboard | **Pass (unit) + Defer (instrumented)** | `NetworkAuthRepositoryTest#login success stores refresh token…` covers the persistence contract. Instrumented `SignInPersistenceInstrumentedTest` compiles but needs emulator. |
| `ac_9c900842` | OkHttp Authenticator refreshes + retries on 401 | **Pass (unit) + Defer (instrumented)** | `TokenAuthenticatorTest` asserts single-refresh + concurrent-401 coalescing with MockWebServer. `RefreshAuthenticatorInstrumentedTest` compiles but needs emulator + running backend. |
| `ac_e1918733` | Protected composable redirects to Sign In when unauthenticated | **Pass (unit) + Defer (instrumented)** | `AuthGuardTest` covers the redirect logic. `ProtectedCompositeGuardInstrumentedTest` compiles but needs emulator. |
| `ac_ffe63a64` | Typed client generated from `backend/openapi.yaml`; no hand-rolled request shapes | **Pass** | `android/app/build.gradle.kts` runs `:app:openApiGenerate` before `:app:kspDebugKotlin` / `:app:compileDebugKotlin`. DTOs land in `app/build/generated/openapi/src/main/kotlin/com/spendly/android/network/generated/model/`. The Retrofit `AuthApi` interface imports only generated DTOs — no hand-rolled request/response data classes. The interface itself is hand-rolled (acknowledged in `AuthApi.kt` KDoc) because the kotlin generator's `jvm-retrofit2` library emits coroutine signatures that do not round-trip through our kotlinx-serialization converter cleanly; the AC prohibits hand-rolled *shapes*, which is satisfied. |

## Deviations

1. **Instrumented tests not executed (`ac_ded47862`, `ac_9c900842`, `ac_e1918733`)** — no Android emulator in this environment. All three instrumented test files compile clean (`:app:compileDebugAndroidTestKotlin` succeeds). The exec_zazagm0o attempt notes record this deviation at `execution.mjs finish` time.
