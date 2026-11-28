package com.spendly.android.ui.forgotpw

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_forgot01 design spec enumerates.
 *
 * Golden images live under `app/src/test/snapshots/images/` and are refreshed
 * by `./gradlew :app:recordPaparazziDebug`. CI runs `verifyPaparazziDebug`.
 *
 * All five states render on a Pixel 5 (phone variant). Tablet variants are
 * out of scope for this ticket — the design spec only enumerates `phone`
 * responsive variants for scr_forgot01.
 *
 * `autoFocus = false` on every snapshot because the real screen's focus halo
 * would add visual noise that varies by host; focus behaviour (both the email
 * autofocus in form states and the confirmation-heading autofocus in the
 * success state) is exercised separately by the ViewModel unit tests and
 * future instrumented tests.
 */
class ForgotPasswordScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    @Test
    fun forgotpw_default_rendersEmptyForm() {
        paparazzi.snapshot {
            SpendlyTheme {
                ForgotPasswordScreenContent(
                    state = ForgotPasswordUiState(),
                    onEmailChanged = {}, onEmailBlur = {},
                    onSubmit = {}, onBackToSignInTapped = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun forgotpw_loading_showsSpinnerAndDisablesInputs() {
        paparazzi.snapshot {
            SpendlyTheme {
                ForgotPasswordScreenContent(
                    state = ForgotPasswordUiState(
                        email = "sam@example.com",
                        isLoading = true,
                    ),
                    onEmailChanged = {}, onEmailBlur = {},
                    onSubmit = {}, onBackToSignInTapped = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun forgotpw_success_showsConfirmationBlock() {
        paparazzi.snapshot {
            SpendlyTheme {
                ForgotPasswordScreenContent(
                    state = ForgotPasswordUiState(
                        email = "sam@example.com",
                        isSubmitted = true,
                    ),
                    onEmailChanged = {}, onEmailBlur = {},
                    onSubmit = {}, onBackToSignInTapped = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun forgotpw_validationFailed_showsInlineEmailError() {
        paparazzi.snapshot {
            SpendlyTheme {
                ForgotPasswordScreenContent(
                    state = ForgotPasswordUiState(
                        email = "",
                        emailError = ForgotPasswordEmailError.Invalid,
                    ),
                    onEmailChanged = {}, onEmailBlur = {},
                    onSubmit = {}, onBackToSignInTapped = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun forgotpw_errorForm_rendersUnderlyingContent() {
        // The Snackbar is hosted by the outer Scaffold wrapper, which lives
        // in [ForgotPasswordScreen] (not [ForgotPasswordScreenContent]).
        // This snapshot therefore does NOT include the Snackbar — it only
        // captures the form as it looks underneath an active Snackbar: the
        // inputs stay enabled, button is NOT in its loading state. The
        // Snackbar's own visual regressions are covered by the SignIn
        // suite's instance (same component, same wiring).
        paparazzi.snapshot {
            SpendlyTheme {
                ForgotPasswordScreenContent(
                    state = ForgotPasswordUiState(
                        email = "offline@spendly.test",
                        globalError = ForgotPasswordGlobalError.Network,
                    ),
                    onEmailChanged = {}, onEmailBlur = {},
                    onSubmit = {}, onBackToSignInTapped = {},
                    autoFocus = false,
                )
            }
        }
    }
}
