package com.spendly.android.ui.forgotpw

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.PasswordResetResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Inline email validation reasons for scr_forgot01.
 *
 * The design spec collapses empty + malformed into one message ("Enter a
 * valid email.") so a single reason is sufficient — the view never has to
 * disambiguate.
 */
enum class ForgotPasswordEmailError { Invalid }

/**
 * Non-inline error surfaces for scr_forgot01.
 *
 * NOTE there is intentionally no "EmailNotFound" case. The server always
 * returns 202 regardless of whether the address is on file (account
 * enumeration guard), so the ViewModel never sees that result and the UI
 * never branches on it.
 */
sealed interface ForgotPasswordGlobalError {
    /** Could not reach the server. Shows a Snackbar with a Retry action. */
    data object Network : ForgotPasswordGlobalError
}

/**
 * Snapshot of every field + error the composable needs to render.
 *
 * `isSubmitted = true` is the terminal "success" state — the form region is
 * replaced by a confirmation block and the user is left to tap "Back to sign
 * in" at their own pace. There is deliberately no auto-redirect.
 */
data class ForgotPasswordUiState(
    val email: String = "",
    val emailError: ForgotPasswordEmailError? = null,
    val globalError: ForgotPasswordGlobalError? = null,
    val isLoading: Boolean = false,
    val isSubmitted: Boolean = false,
)

/** One-shot navigation signals the composable drains via [ForgotPasswordViewModel.events]. */
sealed interface ForgotPasswordEvent {
    /** User tapped the "Back to sign in" Link. */
    data object NavigateToSignIn : ForgotPasswordEvent
}

/**
 * ViewModel for the Forgot Password screen (scr_forgot01).
 *
 * Mirrors the Sign-in pattern:
 *  - StateFlow holds a snapshot [ForgotPasswordUiState] of every input + error.
 *  - A SharedFlow buffers one-shot navigation events.
 *  - Field edits clear both the inline error for that field and any pending
 *    globalError — this is what dismisses the network Snackbar when the
 *    user starts typing (the SignIn LaunchedEffect watching `globalError`
 *    cancels the moment it transitions to null).
 */
@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ForgotPasswordUiState())
    val state: StateFlow<ForgotPasswordUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ForgotPasswordEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<ForgotPasswordEvent> = _events.asSharedFlow()

    /** Typing in the Email input. Clears inline + global errors so the Snackbar dismisses. */
    fun onEmailChanged(value: String) {
        _state.update {
            it.copy(email = value, emailError = null, globalError = null)
        }
    }

    /** Called from the field's `onFocusChanged` handler when focus leaves. */
    fun onEmailBlur() {
        _state.update { it.copy(emailError = validateEmail(it.email)) }
    }

    /** Explicit dismissal used when the Snackbar auto-hides or the user swipes. */
    fun onSnackbarDismissed() {
        _state.update { it.copy(globalError = null) }
    }

    /** User tapped the "Back to sign in" Link (visible in every state). */
    fun onBackToSignInTapped() {
        _state.update { it.copy(globalError = null) }
        viewModelScope.launch { _events.emit(ForgotPasswordEvent.NavigateToSignIn) }
    }

    /**
     * Called when the user taps the "Send reset link" button. Also used as
     * the Snackbar "Retry" action — same semantics.
     *
     * A second tap while a request is in flight is silently ignored; the
     * button is also disabled by the view so this only fires if an external
     * caller (e.g. a UI test) races the tap.
     */
    fun onSubmit() {
        val current = _state.value
        if (current.isLoading) return

        val emailError = validateEmail(current.email)
        if (emailError != null) {
            _state.update {
                it.copy(
                    emailError = emailError,
                    // Spec: Button stays ENABLED on validation_failed; we do
                    // not flip isLoading here. Also clear any stale global
                    // error so the user sees the inline helper, not the last
                    // attempt's Snackbar.
                    globalError = null,
                )
            }
            return
        }

        _state.update { it.copy(isLoading = true, globalError = null) }

        viewModelScope.launch {
            val result = authRepository.requestPasswordReset(current.email.trim())
            when (result) {
                PasswordResetResult.Success -> _state.update {
                    // Server accepted the request. Flip into the terminal
                    // success state; the user stays on the screen and
                    // reads the confirmation block until they tap "Back
                    // to sign in" (no auto-redirect).
                    it.copy(isLoading = false, isSubmitted = true)
                }

                PasswordResetResult.NetworkError -> _state.update {
                    it.copy(
                        isLoading = false,
                        globalError = ForgotPasswordGlobalError.Network,
                    )
                }
            }
        }
    }

    /**
     * Validates the email the same way RegisterViewModel does — reject empty
     * + malformed in one combined check so the message "Enter a valid
     * email." is accurate for both failure modes.
     */
    private fun validateEmail(value: String): ForgotPasswordEmailError? =
        if (EMAIL_REGEX.matches(value.trim())) null else ForgotPasswordEmailError.Invalid

    companion object {
        // Mirrors the RegisterViewModel regex so email validation stays
        // consistent across the auth surface. Rejects empty/whitespace and
        // obvious malformed cases while remaining permissive of long TLDs +
        // plus-addressing.
        private val EMAIL_REGEX =
            Regex("""^[A-Za-z0-9+._%\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$""")
    }
}
