package com.spendly.android.ui.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.LoginResult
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
 * Reasons a Sign-in field can fail validation. The composable maps these to
 * user-facing strings via `strings.xml`; the ViewModel never touches resources.
 *
 * Login validation is deliberately permissive — we do NOT pattern-match the
 * email, we only reject empty inputs. The server is the source of truth for
 * credential validity (that surfaces as [SignInGlobalError.InvalidCredentials]).
 */
enum class SignInEmailError { Empty }
enum class SignInPasswordError { Empty }

/** Non-inline error surfaces (401 / network). Rendered as a Snackbar + inline row. */
sealed interface SignInGlobalError {
    /** Server returned 401. Shows a top Snackbar and an inline row under password. */
    data object InvalidCredentials : SignInGlobalError

    /** Could not reach the server. Shows a top Snackbar only. */
    data object Network : SignInGlobalError
}

/** Snapshot of every field + error the composable needs to render. */
data class SignInUiState(
    val email: String = "",
    val password: String = "",
    val emailError: SignInEmailError? = null,
    val passwordError: SignInPasswordError? = null,
    val globalError: SignInGlobalError? = null,
    val isLoading: Boolean = false,
) {
    /** True when at least one inline field error is present. */
    val hasAnyFieldError: Boolean
        get() = emailError != null || passwordError != null
}

/** One-shot navigation signals the composable drains via [SignInViewModel.events]. */
sealed interface SignInEvent {
    data object NavigateToDashboard : SignInEvent
    data object NavigateToForgotPassword : SignInEvent
    data object NavigateToRegister : SignInEvent
}

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SignInEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<SignInEvent> = _events.asSharedFlow()

    fun onEmailChanged(value: String) {
        _state.update { it.copy(email = value, emailError = null, globalError = null) }
    }

    fun onPasswordChanged(value: String) {
        _state.update { it.copy(password = value, passwordError = null, globalError = null) }
    }

    /** Called from the field's `onFocusChanged` handler when focus leaves. */
    fun onEmailBlur() {
        _state.update { it.copy(emailError = validateEmail(it.email)) }
    }

    fun onPasswordBlur() {
        _state.update { it.copy(passwordError = validatePassword(it.password)) }
    }

    /** Dismiss the 401 inline error and jump to Forgot Password. */
    fun onForgotPasswordTapped() {
        _state.update { it.copy(globalError = null) }
        viewModelScope.launch { _events.emit(SignInEvent.NavigateToForgotPassword) }
    }

    /** Dismiss any errors and jump to Create account. */
    fun onCreateAccountTapped() {
        _state.update { it.copy(globalError = null) }
        viewModelScope.launch { _events.emit(SignInEvent.NavigateToRegister) }
    }

    /** Explicit dismissal used when the Snackbar auto-hides or the user swipes. */
    fun onSnackbarDismissed() {
        _state.update { it.copy(globalError = null) }
    }

    /**
     * Called when the user taps the Sign-in button. Also used as the Snackbar
     * "Retry" action — same semantics.
     */
    fun onSubmit() {
        val current = _state.value
        if (current.isLoading) return

        val emailError = validateEmail(current.email)
        val passwordError = validatePassword(current.password)

        if (emailError != null || passwordError != null) {
            _state.update {
                it.copy(
                    emailError = emailError,
                    passwordError = passwordError,
                    // Spec: Button stays ENABLED on validation_failed; we do not
                    // flip isLoading here. Also clear any stale global error so
                    // the user sees the inline helpers, not last attempt's toast.
                    globalError = null,
                )
            }
            return
        }

        _state.update { it.copy(isLoading = true, globalError = null) }

        viewModelScope.launch {
            val result = authRepository.login(
                email = current.email.trim(),
                password = current.password,
            )
            when (result) {
                LoginResult.Success -> {
                    _state.update { it.copy(isLoading = false) }
                    _events.emit(SignInEvent.NavigateToDashboard)
                }

                LoginResult.InvalidCredentials -> _state.update {
                    it.copy(
                        isLoading = false,
                        globalError = SignInGlobalError.InvalidCredentials,
                    )
                }

                LoginResult.NetworkError -> _state.update {
                    it.copy(
                        isLoading = false,
                        globalError = SignInGlobalError.Network,
                    )
                }
            }
        }
    }

    private fun validateEmail(value: String): SignInEmailError? =
        if (value.trim().isEmpty()) SignInEmailError.Empty else null

    private fun validatePassword(value: String): SignInPasswordError? =
        if (value.isEmpty()) SignInPasswordError.Empty else null
}
