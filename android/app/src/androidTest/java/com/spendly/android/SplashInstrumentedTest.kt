package com.spendly.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.spendly.android.ui.splash.SplashTestTags
import org.junit.Rule
import org.junit.Test

/**
 * Smoke-level instrumentation test that boots MainActivity on a real device /
 * emulator and asserts the Splash wordmark renders. The full splash → sign-in
 * routing is covered by the unit tests in the SplashViewModel suite.
 */
class SplashInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun splash_rendersWordmark() {
        composeRule.onNodeWithTag(SplashTestTags.WORDMARK).assertIsDisplayed()
    }
}
