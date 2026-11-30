package com.spendly.android.ui.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.RegisterResult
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

/** Available currencies for the Register Select, pre-sorted by region. */
object RegisterCurrencies {
    /**
     * Pre-sorted roughly by region rank: USD/CAD/MXN (N.A.) → EUR/GBP/CHF
     * (Europe) → AUD/NZD (Oceania) → JPY/SGD/HKD (Asia-Pacific) → BRL (LatAm).
     * Matches the design spec note "common codes pre-sorted by region".
     */
    val codes: List<String> = listOf(
        "USD", "CAD", "MXN",
        "EUR", "GBP", "CHF",
        "AUD", "NZD",
        "JPY", "SGD", "HKD",
        "BRL",
    )
}

/**
 * Case-insensitive prefix filter for the currency Select's type-ahead behavior.
 *
 * Design spec a11y requires: "Currency Select is keyboard-navigable with type-ahead."
 * Typing "u" / "U" narrows the dropdown to codes starting with U (e.g. USD).
 *
 * A blank/whitespace-only query returns the full list so the user can still see
 * every option. The region-sorted ordering of [codes] is preserved.
 *
 * Extracted to a top-level function so it is covered by a pure JVM unit test
 * without needing Compose UI infra.
 */
fun filterCurrencies(codes: List<String>, query: String): List<String> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return codes
    return codes.filter { it.startsWith(trimmed, ignoreCase = true) }
}

/**
 * Reasons a field can fail validation. The composable maps these to user-facing
 * strings via `strings.xml`; the ViewModel never touches resources.
 */
enum class EmailError { Invalid }
enum class PasswordError { TooShort }
enum class CurrencyError { Missing }

/** Non-inline error surfaces (409 / network). */
sealed interface RegisterGlobalError {
    data object EmailAlreadyRegistered : RegisterGlobalError
    data object Network : RegisterGlobalError
}

/** Snapshot of every field + error the composable needs to render. */
data class RegisterUiState(
    val email: String = "",
    val password: String = "",
    val currency: String? = null,
    val emailError: EmailError? = null,
    val passwordError: PasswordError? = null,
    val currencyError: CurrencyError? = null,
    val globalError: RegisterGlobalError? = null,
    val isLoading: Boolean = false,
) {
    /** True when at least one inline field error is present. */
    val hasAnyFieldError: Boolean
        get() = emailError != null || passwordError != null || currencyError != null
}

/** One-shot navigation signals the composable drains via [RegisterViewModel.events]. */
sealed interface RegisterEvent {
    data object NavigateToDashboard : RegisterEvent
    data object NavigateToSignIn : RegisterEvent
}

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(RegisterUiState())
    val state: StateFlow<RegisterUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<RegisterEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<RegisterEvent> = _events.asSharedFlow()

    /** True once the Currency field has been focused at least once. */
    private var currencyTouched = false

    fun onEmailChanged(value: String) {
        _state.update { it.copy(email = value, emailError = null, globalError = null) }
    }

    fun onPasswordChanged(value: String) {
        _state.update { it.copy(password = value, passwordError = null) }
    }

    fun onCurrencyChanged(value: String) {
        _state.update { it.copy(currency = value, currencyError = null) }
    }

    /** Called from the field's `onFocusChanged` handler when focus leaves. */
    fun onEmailBlur() {
        _state.update { it.copy(emailError = validateEmail(it.email)) }
    }

    fun onPasswordBlur() {
        _state.update { it.copy(passwordError = validatePassword(it.password)) }
    }

    /** Called when the Currency field gains focus; arms blur validation. */
    fun onCurrencyFocus() {
        currencyTouched = true
    }

    fun onCurrencyBlur() {
        // Compose reports an initial unfocused state when the field is first
        // composed. Ignore blur until the user has actually focused the field,
        // so "Choose a currency." never shows on an untouched form.
        if (!currencyTouched) return
        _state.update { it.copy(currencyError = validateCurrency(it.currency)) }
    }

    /** Dismiss the 409 inline error and jump to Sign In. */
    fun onSignInLinkTapped() {
        _state.update { it.copy(globalError = null) }
        viewModelScope.launch { _events.emit(RegisterEvent.NavigateToSignIn) }
    }

    /** Called when the user taps the "Create account" button. */
    fun onSubmit() {
        val current = _state.value
        if (current.isLoading) return

        val emailError = validateEmail(current.email)
        val passwordError = validatePassword(current.password)
        val currencyError = validateCurrency(current.currency)

        if (emailError != null || passwordError != null || currencyError != null) {
            _state.update {
                it.copy(
                    emailError = emailError,
                    passwordError = passwordError,
                    currencyError = currencyError,
                    globalError = null,
                )
            }
            return
        }

        _state.update { it.copy(isLoading = true, globalError = null) }

        viewModelScope.launch {
            val result = authRepository.register(
                email = current.email.trim(),
                password = current.password,
                currencyCode = requireNotNull(current.currency),
            )
            when (result) {
                RegisterResult.Success -> {
                    _state.update { it.copy(isLoading = false) }
                    _events.emit(RegisterEvent.NavigateToDashboard)
                }

                RegisterResult.EmailTaken -> _state.update {
                    it.copy(
                        isLoading = false,
                        globalError = RegisterGlobalError.EmailAlreadyRegistered,
                    )
                }

                RegisterResult.NetworkError -> _state.update {
                    it.copy(
                        isLoading = false,
                        globalError = RegisterGlobalError.Network,
                    )
                }
            }
        }
    }

    private fun validateEmail(value: String): EmailError? =
        if (EMAIL_REGEX.matches(value.trim())) null else EmailError.Invalid

    private fun validatePassword(value: String): PasswordError? =
        if (value.length >= MIN_PASSWORD_LENGTH) null else PasswordError.TooShort

    private fun validateCurrency(value: String?): CurrencyError? =
        if (!value.isNullOrBlank()) null else CurrencyError.Missing

    companion object {
        internal const val MIN_PASSWORD_LENGTH = 8

        // Pragmatic email regex — rejects empty/whitespace and the obvious
        // malformed cases the "Enter a valid email." error is meant to catch,
        // while staying permissive of long TLDs and plus-addressing. Matches
        // the equivalent PWA validator shipped in task_bhsjduhw.
        private val EMAIL_REGEX =
            Regex("""^[A-Za-z0-9+._%\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$""")
    }
}
