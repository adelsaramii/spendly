package com.spendly.android.ui.register

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_signup01 design spec enumerates.
 *
 * Golden images live under `app/src/test/snapshots/images/` and are refreshed
 * by `./gradlew :app:recordPaparazziDebug`. CI runs `verifyPaparazziDebug`.
 *
 * All four states render on a Pixel 5 (phone variant). Tablet variants follow
 * in a dedicated responsive-layout ticket — the design spec only enumerates
 * `phone` responsive variants for this screen today.
 */
class RegisterScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    @Test
    fun register_default_rendersEmptyForm() {
        paparazzi.snapshot {
            SpendlyTheme {
                RegisterScreenContent(
                    state = RegisterUiState(),
                    onEmailChanged = {}, onPasswordChanged = {}, onCurrencyChanged = {},
                    onEmailBlur = {}, onPasswordBlur = {}, onCurrencyFocus = {}, onCurrencyBlur = {},
                    onSubmit = {}, onSignInLinkTapped = {},
                )
            }
        }
    }

    @Test
    fun register_loading_showsSpinnerAndDisablesInputs() {
        paparazzi.snapshot {
            SpendlyTheme {
                RegisterScreenContent(
                    state = RegisterUiState(
                        email = "sam@example.com",
                        password = "longenough",
                        currency = "USD",
                        isLoading = true,
                    ),
                    onEmailChanged = {}, onPasswordChanged = {}, onCurrencyChanged = {},
                    onEmailBlur = {}, onPasswordBlur = {}, onCurrencyFocus = {}, onCurrencyBlur = {},
                    onSubmit = {}, onSignInLinkTapped = {},
                )
            }
        }
    }

    @Test
    fun register_validationFailed_showsInlineErrorsOnEveryField() {
        paparazzi.snapshot {
            SpendlyTheme {
                RegisterScreenContent(
                    state = RegisterUiState(
                        email = "not-an-email",
                        password = "short",
                        currency = null,
                        emailError = EmailError.Invalid,
                        passwordError = PasswordError.TooShort,
                        currencyError = CurrencyError.Missing,
                    ),
                    onEmailChanged = {}, onPasswordChanged = {}, onCurrencyChanged = {},
                    onEmailBlur = {}, onPasswordBlur = {}, onCurrencyFocus = {}, onCurrencyBlur = {},
                    onSubmit = {}, onSignInLinkTapped = {},
                )
            }
        }
    }

    @Test
    fun register_emailTaken_showsInlineEmailErrorWithSignInLink() {
        paparazzi.snapshot {
            SpendlyTheme {
                RegisterScreenContent(
                    state = RegisterUiState(
                        email = "taken@spendly.test",
                        password = "longenough",
                        currency = "USD",
                        globalError = RegisterGlobalError.EmailAlreadyRegistered,
                    ),
                    onEmailChanged = {}, onPasswordChanged = {}, onCurrencyChanged = {},
                    onEmailBlur = {}, onPasswordBlur = {}, onCurrencyFocus = {}, onCurrencyBlur = {},
                    onSubmit = {}, onSignInLinkTapped = {},
                )
            }
        }
    }
}
