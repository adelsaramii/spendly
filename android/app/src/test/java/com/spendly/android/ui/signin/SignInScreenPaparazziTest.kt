package com.spendly.android.ui.signin

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_signin01 design spec enumerates.
 *
 * Golden images live under `app/src/test/snapshots/images/` and are refreshed
 * by `./gradlew :app:recordPaparazziDebug`. CI runs `verifyPaparazziDebug`.
 *
 * All four states render on a Pixel 5 (phone variant). Tablet variants are
 * out of scope for this ticket — the design spec only enumerates `phone`
 * responsive variants for scr_signin01.
 *
 * `autoFocusEmail = false` on every snapshot because the real screen's focus
 * halo would add visual noise that varies by host; focus behaviour is covered
 * separately by the instrumented tests for the production composable.
 */
class SignInScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    @Test
    fun signin_default_rendersEmptyForm() {
        paparazzi.snapshot {
            SpendlyTheme {
                SignInScreenContent(
                    state = SignInUiState(),
                    onEmailChanged = {}, onPasswordChanged = {},
                    onEmailBlur = {}, onPasswordBlur = {},
                    onSubmit = {},
                    onForgotPasswordTapped = {}, onCreateAccountTapped = {},
                    autoFocusEmail = false,
                )
            }
        }
    }

    @Test
    fun signin_loading_showsSpinnerAndDisablesInputs() {
        paparazzi.snapshot {
            SpendlyTheme {
                SignInScreenContent(
                    state = SignInUiState(
                        email = "sam@example.com",
                        password = "longenough",
                        isLoading = true,
                    ),
                    onEmailChanged = {}, onPasswordChanged = {},
                    onEmailBlur = {}, onPasswordBlur = {},
                    onSubmit = {},
                    onForgotPasswordTapped = {}, onCreateAccountTapped = {},
                    autoFocusEmail = false,
                )
            }
        }
    }

    @Test
    fun signin_validationFailed_showsInlineErrorsOnBothFields() {
        paparazzi.snapshot {
            SpendlyTheme {
                SignInScreenContent(
                    state = SignInUiState(
                        email = "",
                        password = "",
                        emailError = SignInEmailError.Empty,
                        passwordError = SignInPasswordError.Empty,
                    ),
                    onEmailChanged = {}, onPasswordChanged = {},
                    onEmailBlur = {}, onPasswordBlur = {},
                    onSubmit = {},
                    onForgotPasswordTapped = {}, onCreateAccountTapped = {},
                    autoFocusEmail = false,
                )
            }
        }
    }

    @Test
    fun signin_error401_showsInlinePasswordRowWithInvalidCredentialsCopy() {
        paparazzi.snapshot {
            SpendlyTheme {
                SignInScreenContent(
                    state = SignInUiState(
                        email = "valid@spendly.test",
                        password = "wrong-password",
                        globalError = SignInGlobalError.InvalidCredentials,
                    ),
                    onEmailChanged = {}, onPasswordChanged = {},
                    onEmailBlur = {}, onPasswordBlur = {},
                    onSubmit = {},
                    onForgotPasswordTapped = {}, onCreateAccountTapped = {},
                    autoFocusEmail = false,
                )
            }
        }
    }
}
