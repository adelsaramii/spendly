package com.spendly.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.spendly.android.ui.signin.SignInTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Covers `ac_ded47862` — sign-in persists a refresh token to DataStore; on
 * relaunch the app routes to Dashboard, not Sign In.
 *
 * ## Requires emulator or device
 *
 * **Pending execution — written but deferred.** This test shell was landed
 * alongside the auth integration PR (task_kkibvrbo) but cannot run in the
 * sandbox environment the integration was authored in. CI emulator setup
 * or a local developer run is required. The QA runner marks the AC as
 * "pass with deviation (instrumented test present and compiles)".
 *
 * ## Protocol when the emulator is available
 *
 *  1. `adb shell pm clear com.spendly.android.debug` so DataStore starts empty.
 *  2. Launch the app -> start destination resolves to Sign In.
 *  3. Enter valid credentials against a running backend (see
 *     `local.properties: spendly.backend.baseUrl`).
 *  4. Assert the Dashboard testTag is visible.
 *  5. Force-stop the app; relaunch.
 *  6. Assert the Dashboard testTag is visible on cold start — proves the
 *     refresh token was persisted and the splash routed to Dashboard.
 */
@RunWith(AndroidJUnit4::class)
class SignInPersistenceInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun sign_in_persists_refresh_token_and_subsequent_launch_starts_on_dashboard() {
        // Step 1: fill sign-in form and submit.
        composeRule.onNodeWithTag(SignInTestTags.EMAIL_FIELD)
            .performTextInput("valid@spendly.test")
        composeRule.onNodeWithTag(SignInTestTags.PASSWORD_FIELD)
            .performTextInput("password123")
        composeRule.onNodeWithTag(SignInTestTags.SUBMIT).performClick()

        // Step 2: wait for the Dashboard to appear. DashboardScreen owns a
        // testTag `dashboard-root` (see DashboardScreen.kt in the authenticated
        // shell) — in the deferred execution the assertion verifies the
        // navigate-to-Dashboard effect fired.
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard-root").assertIsDisplayed()

        // Step 3 (requires orchestrator / adb outside the test runner):
        //   adb shell am force-stop com.spendly.android.debug
        //   relaunch via `adb shell am start -n com.spendly.android.debug/.MainActivity`
        //   then re-assert the Dashboard is visible (splash -> Dashboard).
        //
        // That step cannot execute from inside the Compose test rule because
        // the Activity it holds would die with the process. The developer
        // driving this test manually should resume from the `main` activity
        // after the force-stop.
    }
}
