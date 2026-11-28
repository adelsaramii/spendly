package com.spendly.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.LogoutResult
import com.spendly.android.data.settings.SettingsRepository
import com.spendly.android.data.settings.SettingsResult
import com.spendly.android.data.settings.UserPreferences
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
 * The render-mode of the Settings screen (scr_settng01). Maps 1:1 onto
 * the three terminal flavours of [SettingsResult] plus the shared
 * identity-header / row-stack shape that every mode renders.
 */
enum class SettingsMode { Loading, Data, Error }

/**
 * View data for the identity header. Decomposed here so Paparazzi can
 * render each variant (hydrated / skeleton / error-placeholder) from a
 * static [SettingsUiState] fixture.
 */
data class UserHeader(
    val email: String,
    /** Two-letter uppercase initials derived from [email]. */
    val initials: String,
)

/**
 * Which SettingsRow slot a given row occupies. One enum avoids a
 * separate list of boolean flags per row, and keeps click dispatch a
 * single `when` in the ViewModel.
 */
enum class SettingsRowKind { Currency, Categories, About }

/**
 * View data for a single SettingsRow. The trailing value is already
 * resolved against the current [SettingsMode]: `Data` rows carry the
 * live value, `Error` rows carry `—`, and `Loading` rows carry `null`
 * so the composable can render a skeleton glyph in its place.
 */
data class SettingsRowData(
    val kind: SettingsRowKind,
    /**
     * Resolved trailing value — `"USD"` for the Currency row, `"1.0.0"`
     * for the About row. `null` means the composable should render a
     * skeleton or placeholder glyph instead. The Categories row's
     * trailing chevron is the composable's concern; its `trailingValue`
     * is always `null` so the Categories row stays stable across modes.
     */
    val trailingValue: String?,
)

/**
 * Snapshot of every field the Settings screen renders. Pure-data so the
 * stateless `SettingsContent` composable can be driven directly from
 * Paparazzi fixtures without materializing a ViewModel.
 */
data class SettingsUiState(
    val mode: SettingsMode = SettingsMode.Loading,
    /** Null on first Loading frame; populated on Data or placeholder on Error. */
    val user: UserHeader? = null,
    /** Three-row stack. Always rendered; trailing values react to [mode]. */
    val rows: List<SettingsRowData> = DEFAULT_ROWS,
    /** Whether the sign-out AlertDialog is currently open. */
    val signOutDialogOpen: Boolean = false,
    /**
     * Logout request in flight. When true the confirm button is disabled +
     * swapped for an indeterminate progress indicator. Cancel is
     * disabled too so the dialog can't be dismissed mid-call and leave
     * the local session half-cleared.
     */
    val signOutInProgress: Boolean = false,
    /**
     * `true` if the previous logout attempt failed. The dialog renders
     * a short retry-prompt line and keeps the confirm button enabled so
     * the user can try again. Cleared at the start of each retry.
     */
    val signOutErrorVisible: Boolean = false,
) {
    companion object {
        /**
         * Stable row order for the three-row stack. The Settings screen's
         * design spec enumerates the order explicitly: Currency, then
         * Categories, then About. On Loading all three carry a `null`
         * trailing value (composable renders a skeleton); downstream
         * states replace each in place.
         */
        val DEFAULT_ROWS: List<SettingsRowData> = listOf(
            SettingsRowData(SettingsRowKind.Currency, trailingValue = null),
            SettingsRowData(SettingsRowKind.Categories, trailingValue = null),
            SettingsRowData(SettingsRowKind.About, trailingValue = null),
        )
    }
}

/**
 * One-shot navigation + action signals from the Settings screen. The
 * stateful screen host collects these and routes to the real
 * destination (or a Snackbar placeholder while the destination's
 * ticket is unshipped).
 */
sealed interface SettingsEvent {
    /**
     * User tapped the Currency row. Host routes to the Currency picker
     * once story_f5ciyw89 lands; shows a Snackbar placeholder until then.
     */
    data object NavigateToCurrencyPicker : SettingsEvent

    /**
     * User tapped the Categories row. Host routes to the Categories
     * screen once story_khqdkjl3 lands; shows a Snackbar placeholder
     * until then.
     */
    data object NavigateToCategories : SettingsEvent

    /**
     * User tapped the About row. Stub: shows a Snackbar placeholder
     * until the About screen ticket lands.
     */
    data object NavigateToAbout : SettingsEvent

    /**
     * User confirmed Sign out and the session has been cleared. Host
     * routes to [com.spendly.android.ui.SpendlyRoutes.SIGN_IN] and pops
     * the entire back stack (ac_d5d6482f / ac_d9dc2503). The underlying
     * [com.spendly.android.data.auth.AuthRepository.sessionState] has
     * already transitioned to SignedOut by the time this event fires.
     */
    data object NavigateToSignIn : SettingsEvent
}

/**
 * ViewModel for scr_settng01.
 *
 *  - [state] is a [StateFlow] snapshot of every field the screen renders.
 *  - [events] buffers one-shot nav / action signals; `extraBufferCapacity=1`
 *    matches the Dashboard + Add/Edit precedent so `tryEmit` never drops
 *    a tap that lands during a configuration change.
 *  - The VM collects [SettingsRepository.preferences] from init so the
 *    screen renders Loading first, then hydrates when the repo emits.
 *  - The sign-out flow is a two-step confirm pattern mirroring
 *    EditExpense's delete flow: tap opens an AlertDialog, Cancel closes,
 *    Confirm runs the repository logout. On success the dialog closes
 *    and a one-shot [SettingsEvent.NavigateToSignIn] fires so the host
 *    can wipe the back stack. On failure the dialog stays open with an
 *    inline error so the user can retry.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            settingsRepository.preferences.collect { result ->
                _state.update { current -> projectResultIntoState(current, result) }
            }
        }
    }

    /** User tapped the Currency row. Host handles the destination. */
    fun onCurrencyTapped() {
        _events.tryEmit(SettingsEvent.NavigateToCurrencyPicker)
    }

    /** User tapped the Categories row. Host handles the destination. */
    fun onCategoriesTapped() {
        _events.tryEmit(SettingsEvent.NavigateToCategories)
    }

    /** User tapped the About row. Host handles the destination. */
    fun onAboutTapped() {
        _events.tryEmit(SettingsEvent.NavigateToAbout)
    }

    /**
     * User tapped the "Sign out" footer button. Opens the confirm dialog.
     * Starts with no in-flight work and no prior error so a fresh tap
     * after a cancelled error attempt doesn't resurrect the error line.
     */
    fun onSignOutTapped() {
        _state.update {
            it.copy(
                signOutDialogOpen = true,
                signOutInProgress = false,
                signOutErrorVisible = false,
            )
        }
    }

    /**
     * User tapped Cancel inside the confirm dialog. Closes without
     * emitting. Ignored while a logout is in flight so the
     * repository's clear-and-flip transaction can complete atomically.
     */
    fun onDismissSignOut() {
        if (_state.value.signOutInProgress) return
        _state.update {
            it.copy(
                signOutDialogOpen = false,
                signOutErrorVisible = false,
            )
        }
    }

    /**
     * User tapped the destructive confirm. Marks the dialog as in-flight,
     * calls [AuthRepository.logout], and on success closes the dialog +
     * emits [SettingsEvent.NavigateToSignIn] so the host can wipe the
     * back stack and route to Sign-in (ac_d5d6482f / ac_d9dc2503).
     * On failure the dialog stays open with an inline error line so the
     * user can retry without re-navigating.
     */
    fun onConfirmSignOut() {
        if (_state.value.signOutInProgress) return
        _state.update {
            it.copy(
                signOutInProgress = true,
                signOutErrorVisible = false,
            )
        }
        viewModelScope.launch {
            when (authRepository.logout()) {
                LogoutResult.Success -> {
                    _state.update {
                        it.copy(
                            signOutDialogOpen = false,
                            signOutInProgress = false,
                            signOutErrorVisible = false,
                        )
                    }
                    _events.tryEmit(SettingsEvent.NavigateToSignIn)
                }
                LogoutResult.NetworkError -> {
                    _state.update {
                        it.copy(
                            signOutInProgress = false,
                            signOutErrorVisible = true,
                        )
                    }
                }
            }
        }
    }

    /**
     * Pure reducer: given the current UI state and a repository emission,
     * return the next UI state. Public-less reducer kept outside init
     * so Paparazzi fixtures can bypass the Flow entirely by constructing
     * a [SettingsUiState] directly.
     */
    private fun projectResultIntoState(
        current: SettingsUiState,
        result: SettingsResult,
    ): SettingsUiState = when (result) {
        SettingsResult.Loading -> current.copy(
            mode = SettingsMode.Loading,
            // Keep any previously resolved rows visible during a refresh;
            // if we're entering Loading for the first time the default
            // `null`-trailing rows already drive the skeleton render.
            user = null,
            rows = SettingsUiState.DEFAULT_ROWS,
        )
        is SettingsResult.Data -> current.copy(
            mode = SettingsMode.Data,
            user = UserHeader(
                email = result.preferences.email,
                initials = initialsFor(result.preferences.email),
            ),
            rows = rowsForData(result.preferences),
        )
        is SettingsResult.Error -> current.copy(
            mode = SettingsMode.Error,
            // Keep the identity slot populated with the placeholder shape
            // so the TopAppBar / avatar frame doesn't visually collapse.
            // The composable renders an empty-state avatar in Error mode;
            // the email line falls back to the "—" copy already carried
            // on the row-level placeholder strings.
            user = null,
            rows = ROWS_ERROR_PLACEHOLDER,
        )
    }

    private fun rowsForData(preferences: UserPreferences): List<SettingsRowData> = listOf(
        SettingsRowData(SettingsRowKind.Currency, trailingValue = preferences.currencyCode),
        SettingsRowData(SettingsRowKind.Categories, trailingValue = null),
        SettingsRowData(SettingsRowKind.About, trailingValue = preferences.appVersion),
    )

    companion object {
        /**
         * Error-mode row stack: every trailing value shows the "—"
         * placeholder glyph, which matches the design spec
         * ("SettingsRow entries render with placeholder trailing values
         * like '—'").
         */
        internal val ROWS_ERROR_PLACEHOLDER: List<SettingsRowData> = listOf(
            SettingsRowData(SettingsRowKind.Currency, trailingValue = PLACEHOLDER_DASH),
            SettingsRowData(SettingsRowKind.Categories, trailingValue = null),
            SettingsRowData(SettingsRowKind.About, trailingValue = PLACEHOLDER_DASH),
        )

        /**
         * Two-letter uppercase initials derived from an email. Falls back
         * to the first visible glyph (or `"?"` on an empty input) so
         * the Avatar never renders empty. Public-less + pure so tests
         * can fence every branch without a ViewModel.
         */
        internal fun initialsFor(email: String): String {
            val trimmed = email.trim()
            if (trimmed.isEmpty()) return "?"
            val localPart = trimmed.substringBefore('@')
            if (localPart.isEmpty()) return trimmed.first().uppercase()
            val chunks = localPart.split(Regex("""[._\-+]"""))
                .filter { it.isNotBlank() }
            return when {
                chunks.size >= 2 -> {
                    (chunks[0].first().toString() + chunks[1].first()).uppercase()
                }
                localPart.length >= 2 -> localPart.take(2).uppercase()
                else -> localPart.uppercase()
            }
        }

        private const val PLACEHOLDER_DASH: String = "—" // em-dash
    }
}
