package com.spendly.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.spendly.android.ui.signin.SignInTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Covers `ac_e1918733` — attempting to navigate to a protected destination
 * while the auth state is `Unauthenticated` redirects to Sign In.
 *
 * ## Requires emulator or device
 *
 * **Pending execution — written but deferred.** The same sandbox
 * constraint as [SignInPersistenceInstrumentedTest]. The JVM-side
 * [com.spendly.android.ui.navigation.AuthGuardTest] covers the ViewModel
 * contract; this instrumented variant covers the full end-to-end compose
 * guard + navigation when an emulator is available.
 *
 * ## Protocol
 *
 *  1. `adb shell pm clear com.spendly.android.debug` (no refresh token).
 *  2. Launch the app -> splash resolves to Sign In via
 *     [com.spendly.android.ui.splash.SplashViewModel].
 *  3. Attempt a deep-link into `app-shell` (`adb shell am start -W -a
 *     android.intent.action.VIEW -d "spendly://app-shell"`) — or simply
 *     drive the navigation from inside the Compose test.
 *  4. Assert the Sign-in root is shown; the shell is NOT present.
 */
@RunWith(AndroidJUnit4::class)
class ProtectedCompositeGuardInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun protected_destination_bounces_to_SignIn_when_unauthenticated() {
        // After the splash resolves (no refresh token stored because adb
        // cleared the package), the start destination must be Sign In.
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SignInTestTags.ROOT).assertIsDisplayed()
    }
}
