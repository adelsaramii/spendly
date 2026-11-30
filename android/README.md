# Spendly Android

Kotlin + Jetpack Compose native client for Spendly. Single-activity shell,
Navigation Compose–routed, Hilt DI, Retrofit + OkHttp for the REST API,
DataStore for the auth session.

## Prerequisites

- JDK 17 (the project toolchain is pinned to 17; JDK 21 also works for Gradle).
- Android Studio Koala Feature Drop (`2024.1.2`) or newer, or just the Android
  command-line tools + an SDK platform for API 34.
- `ANDROID_HOME` / `ANDROID_SDK_ROOT` pointing at a local Android SDK with:
  - `platforms;android-34`
  - `build-tools;34.0.0`
  - `platform-tools`
  - `emulator` and at least one AVD (for `connectedDebugAndroidTest`)

## Install

The Gradle wrapper boots itself; no extra install step is required. The first
build downloads AGP 8.5.2, Kotlin 2.0.21, and the Compose BoM.

```bash
cd android
./gradlew help
```

## Build

```bash
# Debug APK — produced at app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleDebug

# Release APK (debug-signed for local verification only — CI swaps in the real key)
./gradlew :app:assembleRelease
```

## Run on an emulator or device

```bash
# Boot an AVD first (any Android 8.0+, API 26).
./gradlew :app:installDebug
adb shell am start -n com.spendly.android.debug/com.spendly.android.MainActivity
```

The launcher shows the Splash wordmark on the warm paper brand surface
(`#F6F1E7`). While the splash is on screen it reads the `refresh_token` key
from the auth DataStore and routes to:

- **Sign In** (`sign-in`) — no token stored (the default for a fresh install).
- **Dashboard** (`dashboard`) — a token is stored.

Both destinations are stubs in this ticket; real screens land in
`task_kkibvrbo` (Sign In) and later dashboard tickets.

## Swapping the backend base URL

The app reads the backend URL from `BuildConfig.BACKEND_BASE_URL`, which is
populated at build time from `local.properties` at the module root
(`android/local.properties`, gitignored).

Create the file if it does not exist and set:

```properties
# android/local.properties
spendly.backend.baseUrl=http://10.0.2.2:8080/
```

Common values:

| Target                       | `spendly.backend.baseUrl`                          |
| ---------------------------- | -------------------------------------------------- |
| Backend on host (emulator)   | `http://10.0.2.2:8080/`                            |
| Backend on host (USB device) | `http://localhost:8080/` after `adb reverse tcp:8080 tcp:8080` |
| Staging                      | `https://api.staging.spendly.example.com/`         |
| Production                   | `https://api.spendly.example.com/`                 |

Rebuild after changing: `./gradlew :app:assembleDebug`.

If the key is absent, the build defaults to `http://10.0.2.2:8080/` so the
Android emulator can reach a locally-running Spring backend without any config.

### Cleartext HTTP (debug builds only)

Android blocks cleartext HTTP by default. The **debug** build ships a network
security config (`app/src/debug/res/xml/network_security_config.xml`, wired in
by `app/src/debug/AndroidManifest.xml`) that permits cleartext to these local
development hosts only:

| Host        | Used for                                             |
| ----------- | ---------------------------------------------------- |
| `10.0.2.2`  | Android emulator alias for the host machine          |
| `10.0.3.2`  | Genymotion alias for the host machine                |
| `localhost` | Physical device with `adb reverse tcp:8080 tcp:8080` |
| `127.0.0.1` | Same as `localhost`                                  |

Any other `http://` URL is still blocked in debug, including a LAN IP. For a
USB device, prefer `adb reverse tcp:8080 tcp:8080` with
`spendly.backend.baseUrl=http://localhost:8080/`, or serve the backend over
HTTPS. Do not widen the allow-list to a whole subnet.

**Release** builds have no network security config and no
`usesCleartextTraffic`, so they are HTTPS-only: a release build pointed at an
`http://` base URL fails every request by design.

## Quality gates

```bash
./gradlew :app:lintDebug                       # Android Lint
./gradlew :app:testDebugUnitTest               # JUnit 4 + Turbine + Paparazzi
./gradlew :app:verifyPaparazziDebug            # Compare committed snapshots
./gradlew :app:recordPaparazziDebug            # Regenerate goldens after an intentional UI change
./gradlew :app:connectedDebugAndroidTest       # Instrumented Compose UI tests (needs emulator / device)
```

## Project layout

```
android/
├─ app/
│  ├─ build.gradle.kts                Module build script (Compose, Hilt, Retrofit, DataStore, Paparazzi wiring)
│  ├─ proguard-rules.pro
│  └─ src/
│     ├─ main/
│     │  ├─ AndroidManifest.xml
│     │  ├─ java/com/spendly/android/
│     │  │  ├─ SpendlyApp.kt          @HiltAndroidApp entry
│     │  │  ├─ MainActivity.kt        setContent → SpendlyNavGraph
│     │  │  ├─ data/auth/             DataStore-backed AuthTokenStore
│     │  │  ├─ di/                    Hilt SingletonComponent bindings
│     │  │  └─ ui/
│     │  │     ├─ SpendlyNavGraph.kt  NavHost + route constants
│     │  │     ├─ splash/             Splash composable + ViewModel + state model
│     │  │     ├─ signin/             Sign In stub (full form lands in task_kkibvrbo)
│     │  │     ├─ dashboard/          Dashboard stub (lands in a later ticket)
│     │  │     └─ theme/              SpendlyTheme + SpendlyTokens (STUB — task_gue5yghh regenerates)
│     │  └─ res/
│     │     ├─ values/tokens.xml      STUB color token slice (mirrors design/system.json)
│     │     ├─ values/strings.xml
│     │     └─ values/themes.xml
│     ├─ test/                        JUnit + Turbine + Paparazzi
│     └─ androidTest/                 Compose UI instrumentation smoke
├─ build.gradle.kts                   Root build (plugin registrations only)
├─ settings.gradle.kts                Module list + repositories
├─ gradle.properties                  JVM args, AndroidX, Kotlin style
├─ gradle/
│  ├─ libs.versions.toml              Version catalog (pinned versions for every dependency)
│  └─ wrapper/                        Gradle wrapper
└─ gradlew / gradlew.bat
```

## Current status

Scaffold only. Real sign-in, dashboard, expense list, and the full token-sync
generator ship in follow-up tickets. The CI pipeline for this module ships
in `task_e3ktoljs`.
