// Top-level build file. Shared plugin declarations live here; each plugin is
// actually applied inside the module that needs it (currently :app only).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.paparazzi) apply false
    // Declared once at the top so the Gradle plugin classpath resolves the
    // same version across modules. Actually applied inside :app where the
    // generated sources are compiled.
    alias(libs.plugins.openapi.generator) apply false
}
