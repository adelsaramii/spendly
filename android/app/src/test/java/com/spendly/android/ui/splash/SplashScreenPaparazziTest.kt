package com.spendly.android.ui.splash

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Baseline Paparazzi screenshot of the Splash composable, asserting the brand
 * mark renders on the warm paper surface. Golden images land under
 * `app/src/test/snapshots/images/` the first time this test runs with
 * `./gradlew :app:recordPaparazziDebug`.
 */
class SplashScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    @Test
    fun splash_default_rendersBrandMark() {
        paparazzi.snapshot {
            SpendlyTheme {
                SplashContent()
            }
        }
    }
}
