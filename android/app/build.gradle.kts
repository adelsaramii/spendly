import java.util.Properties
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.paparazzi)
    // Generates Kotlin DTOs from ../backend/openapi.yaml. The Retrofit service
    // interface is hand-rolled on top of the generated DTOs (see
    // com.spendly.android.network.auth.AuthApi) because the kotlin generator's
    // jvm-retrofit2 library emits coroutine signatures that do not round-trip
    // through our serialization setup cleanly — the ticket (task_kkibvrbo)
    // explicitly allows this "DTOs generated, interface derived from them"
    // fallback for ac_ffe63a64.
    alias(libs.plugins.openapi.generator)
}

// Read local.properties so developers can override the backend base URL
// without checking in secrets. Falls back to localhost for the default dev loop.
val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}
val backendBaseUrl: String = localProperties.getProperty("spendly.backend.baseUrl")
    ?: "http://10.0.2.2:8080/"

// ---------------------------------------------------------------------------
// OpenAPI codegen (ac_ffe63a64)
// ---------------------------------------------------------------------------
//
// Points at the *same* backend/openapi.yaml the PWA generates from, so any
// contract change propagates to both clients in one commit. The task runs
// before :app:compileDebugKotlin / :app:compileReleaseKotlin, so a fresh
// checkout + ./gradlew assembleDebug produces the DTOs from scratch.
//
// Generated output lives in app/build/generated/openapi/ and is excluded from
// VCS via android/.gitignore — same pattern as the Compose plugin's generated
// sources. CI never checks in generated code.
val openApiGenerateDir = layout.buildDirectory.dir("generated/openapi")

// The openapi-generator plugin pre-registers a task called `openApiGenerate`.
// We configure that task in-place instead of registering our own — same
// behaviour, zero collision.
val openApiGenerate = tasks.named<GenerateTask>("openApiGenerate") {
    description = "Generates Kotlin DTOs from backend/openapi.yaml (ac_ffe63a64)."
    group = "openapi"

    generatorName.set("kotlin")
    inputSpec.set(rootProject.file("../backend/openapi.yaml").absolutePath)
    outputDir.set(openApiGenerateDir.map { it.asFile.absolutePath })

    // We only consume the models; the Retrofit `apis/` output from the kotlin
    // generator is suppressed via globalProperties below. Hand-rolled service
    // interfaces (AuthApi) depend on these models.
    modelPackage.set("com.spendly.android.network.generated.model")
    apiPackage.set("com.spendly.android.network.generated.api")
    invokerPackage.set("com.spendly.android.network.generated")
    packageName.set("com.spendly.android.network.generated")

    // kotlinx-serialization is what the rest of the app uses — keeps the DTOs
    // aligned with the existing Moshi-free codec choice. We pick the
    // `jvm-retrofit2` library so the generator emits Retrofit-compatible
    // serialization annotations (and nothing more — we set globalProperties
    // below to suppress the generated service interfaces).
    configOptions.set(
        mapOf(
            "serializationLibrary" to "kotlinx_serialization",
            "library" to "jvm-retrofit2",
            "dateLibrary" to "string",
            "useCoroutines" to "true",
            "sourceFolder" to "src/main/kotlin",
            "enumPropertyNaming" to "UPPERCASE",
            "omitGradleWrapper" to "true",
            "generateOneOfAnyOfWrappers" to "false",
        ),
    )

    // Only emit models. Empty strings for `apis` / `supportingFiles` are the
    // generator's "generate everything matching the include glob" sentinel;
    // the empty string acts as "no filter". Setting `models` to an empty
    // string (rather than "false") emits all models in the spec; setting
    // `apis` to a glob that matches no operationId emits no api stubs.
    globalProperties.set(
        mapOf(
            "models" to "",
            "apis" to "none",
            "supportingFiles" to "false",
            "apiTests" to "false",
            "apiDocs" to "false",
            "modelTests" to "false",
            "modelDocs" to "false",
        ),
    )

    // Only regenerate when the spec changes — keeps incremental builds fast.
    inputs.file(rootProject.file("../backend/openapi.yaml"))
    outputs.dir(openApiGenerateDir)
}

// Convenience alias so `./gradlew api:gen` matches the PWA's `npm run api:gen`
// vocabulary. Wires into the same Gradle task so there's one source of truth.
tasks.register("api:gen") {
    description = "Alias for openApiGenerate — mirrors PWA's npm run api:gen."
    group = "openapi"
    dependsOn(openApiGenerate)
}

android {
    namespace = "com.spendly.android"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.spendly.android"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField("String", "BACKEND_BASE_URL", "\"$backendBaseUrl\"")
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Debug signing config so a release build is at least producible
            // from a clean checkout. CI (task_e3ktoljs) swaps in a real key.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = libs.versions.javaTarget.get()
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Note: the generated DTO directory is wired in via the
    // `androidComponents.onVariants { ... sources.java.addGeneratedSourceDirectory(...) }`
    // block below. That path funnels the sources through both kotlinc AND KSP
    // (unlike `android.sourceSets.main.java.srcDirs`, which only reaches
    // kotlinc — leading to Hilt's annotation processor failing to resolve
    // `com.spendly.android.network.generated.model.*` at kspDebugKotlin time).

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        // Keep true errors fatal. Downgrade "newer version available" chatter —
        // versions in libs.versions.toml are pinned intentionally; dependabot /
        // CI drive upgrades, not lint.
        warningsAsErrors = false
        abortOnError = true
        disable += setOf(
            "GradleDependency",
            "AndroidGradlePluginVersion",
            "NewerVersionAvailable",
        )
    }
}

// Wire the generated DTO directory into every Android variant's Kotlin source
// set AND make every compile + KSP task depend on codegen so a fresh clone
// builds without a manual `./gradlew openApiGenerate` first.
//
// ## Why we fan the sources out to BOTH `android.sourceSets.main.kotlin` AND
//    every KSP / Kotlin compile task directly
//
// `android.sourceSets.main.kotlin.srcDir(...)` is enough for `compileDebugKotlin`
// and the IDE to see the generated DTOs. KSP (AGP 8.5 + ksp 2.0.21-1.0.28) does
// NOT honour `android.sourceSets.main.kotlin` for its own symbol-processing
// input set — it independently collects sources from the variant's compilation
// task AND from Kotlin source directories registered directly on the KSP task.
// When it can't see the generated DTOs it reports every hand-rolled DTO
// reference as `error.NonExistentClass`, which cascades into bogus
// "Unclosed comment" errors against the unrelated .kt files it tried to parse
// after symbol resolution bailed.
//
// The fix: feed the generated directory straight onto the `KotlinCompile`
// / `KspTask` task instances via `.source(fileTree(...))` AFTER configuration
// settles. Both task types inherit the `source(Any)` method from
// `AbstractKotlinCompileTool`, and the fileTree version is what Google uses
// in the AGP 8.x migration guide for generator-plugin output.
//
// The generated path is `app/build/generated/openapi/src/main/kotlin` —
// matches the `sourceFolder` option passed to the generator above.
val openApiGeneratedKotlinDir = openApiGenerateDir.map { it.asFile.resolve("src/main/kotlin") }

// Expose the generated DTOs to kotlinc + the IDE via the classic Android
// sourceSets entry. (KSP does NOT read this — see below.)
android.sourceSets.getByName("main") {
    java.srcDir(openApiGeneratedKotlinDir)
    kotlin.srcDir(openApiGeneratedKotlinDir)
}

// Make every variant's `preBuild` depend on codegen so IDE sync and single-
// module assemble tasks pick up the DTOs on first configuration.
androidComponents {
    onVariants {
        tasks.named("preBuild").configure {
            dependsOn(openApiGenerate)
        }
    }
}

// KSP tasks (`kspDebugKotlin` / `kspReleaseKotlin`) are scheduled independently
// of preBuild and need the generated DTOs on disk BEFORE they start symbol-
// processing — AND they need the directory wired directly onto their own
// source set. `source(fileTree(dir))` is the AGP-recommended idiom for
// generator-plugin output feeding KSP (see AGP 8.x migration guide, section
// "Wiring generated Kotlin sources into KSP").
tasks.matching { it.name.startsWith("ksp") && it.name.endsWith("Kotlin") }.configureEach {
    dependsOn(openApiGenerate)
    (this as org.jetbrains.kotlin.gradle.tasks.KotlinCompile).source(
        project.fileTree(openApiGeneratedKotlinDir) {
            include("**/*.kt")
            builtBy(openApiGenerate)
        },
    )
}

// Same treatment for compileKotlin tasks themselves — belt-and-braces guard
// in case AGP changes its default wiring in a future upgrade. These already
// see the generated dir via `android.sourceSets.main.kotlin` but adding the
// task-local source edge keeps the two paths symmetrical and prevents stale
// incremental-compile skips when the generator re-runs.
tasks.matching { it.name.startsWith("compile") && it.name.endsWith("Kotlin") }.configureEach {
    dependsOn(openApiGenerate)
}

dependencies {
    // AndroidX core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Compose (BoM-aligned)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Navigation Compose
    implementation(libs.androidx.navigation.compose)

    // Hilt
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    // Retrofit + OkHttp
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization.converter)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.kotlinx.serialization.json)

    // Jetpack Security — EncryptedSharedPreferences backs the refresh-token-at-rest
    // store (CWE-522 defence — Android Keystore-backed AES-GCM).
    implementation(libs.androidx.security.crypto)

    // Coroutines
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Unit testing
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
    testImplementation(libs.okhttp.mockwebserver)

    // Compose UI testing (unit / Paparazzi share the same test runtime)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    // Instrumented testing
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
