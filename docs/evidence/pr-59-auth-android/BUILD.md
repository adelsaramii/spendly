# Android build evidence

## Commands

```
./gradlew.bat --stop                                         # stop stale daemons holding build/ files
rm -rf app/build
./gradlew.bat :app:compileDebugKotlin                        # BUILD SUCCESSFUL
./gradlew.bat :app:testDebugUnitTest                         # 284 tests, 0 failures
./gradlew.bat :app:compileDebugAndroidTestKotlin             # BUILD SUCCESSFUL
```

## compileDebugKotlin output (tail)

```
> Task :app:checkKotlinGradlePluginConfigurationErrors SKIPPED
> Task :app:openApiGenerate FROM-CACHE
> Task :app:preBuild UP-TO-DATE
> Task :app:preDebugBuild UP-TO-DATE
> Task :app:generateDebugBuildConfig FROM-CACHE
> Task :app:generateDebugResValues FROM-CACHE
> Task :app:checkDebugAarMetadata
> Task :app:mapDebugSourceSetPaths
> Task :app:generateDebugResources FROM-CACHE
> Task :app:mergeDebugResources FROM-CACHE
> Task :app:packageDebugResources FROM-CACHE
> Task :app:parseDebugLocalResources FROM-CACHE
> Task :app:createDebugCompatibleScreenManifests
> Task :app:extractDeepLinksDebug FROM-CACHE
> Task :app:processDebugMainManifest FROM-CACHE
> Task :app:processDebugManifest FROM-CACHE
> Task :app:processDebugManifestForPackage FROM-CACHE
> Task :app:processDebugResources FROM-CACHE
> Task :app:kspDebugKotlin FROM-CACHE
> Task :app:compileDebugKotlin FROM-CACHE

BUILD SUCCESSFUL in 9s
```

## Notes

- openapi-generator (`:app:openApiGenerate`) emits Kotlin DTOs for every schema in `backend/openapi.yaml` into `app/build/generated/openapi/src/main/kotlin/com/spendly/android/network/generated/model/`. Hilt + KSP resolve these DTOs through the AGP variant-sources API wired in `app/build.gradle.kts` lines 206-237.
- An earlier build attempt against a stale `app/build/` reported `error.NonExistentClass` cascades + spurious "Unclosed comment" errors against `AuthApi.kt`, `NetworkAuthRepository.kt`, `AppModule.kt` — resolved by stopping gradle daemons and removing the stale build tree. No source-level changes required.
- Unit-test fix: `NetworkAuthRepositoryTest` was passing the TestScope itself as `applicationScope`, causing `runTest`'s "all children must complete" check to flag the infinite `sessionEvents.invalidations.collect` loop as `UncompletedCoroutinesError`. Fixed by switching to `backgroundScope` (auto-cancelled at end of `runTest`) + `UnconfinedTestDispatcher` (eager execution needed because the repo's `init` block launches hydrate on the application scope and the test reads `.value` synchronously).
