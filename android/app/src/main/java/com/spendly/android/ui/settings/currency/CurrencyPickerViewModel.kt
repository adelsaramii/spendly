package com.spendly.android.ui.settings.currency

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.currency.Currency
import com.spendly.android.data.currency.CurrencyRepository
import com.spendly.android.data.settings.SetCurrencyResult
import com.spendly.android.data.settings.SettingsRepository
import com.spendly.android.data.settings.SettingsResult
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
 * Which top-level mode the Currency picker is rendering.
 *
 *  - [Loading] -> the current preference hasn't landed yet. Rare; the
 *    picker is typically opened from Settings which has already
 *    hydrated the preference. Design spec state `st_crncload`.
 *  - [Data] -> the list is ready to scroll + filter. The common case,
 *    and the only state users will see on a repeat visit. Covers
 *    `st_crncdef1` and `st_crncsrch`.
 */
enum class CurrencyPickerMode { Loading, Data }

/**
 * Immutable snapshot of every field the Currency picker renders.
 *
 *  - `allCurrencies` is the full seed list, cached so a search clear
 *    restores the full set without re-fetching.
 *  - `filteredCurrencies` is `allCurrencies` narrowed by [query] via
 *    [filterCurrencies]. Precomputed in the ViewModel so Paparazzi can
 *    snapshot the filtered state deterministically.
 *  - `selectedCode` is the currently committed code — the one the Radio
 *    renders as active and the list scrolls into view on open. On a
 *    row tap it's updated optimistically; a failed write rolls it back
 *    to `previousSelected`.
 *  - `pendingCode` is non-null only while an in-flight write is being
 *    confirmed. Carried so a future spinner could render on the row;
 *    for now it's purely a guard against overlapping taps.
 *  - `previousSelected` is the pre-tap committed code, kept so error
 *    rollback is a single `_state.update { copy(selectedCode = previousSelected) }`.
 *  - `errorToast` carries the transient toast message string key; the
 *    screen consumes it then calls [onErrorConsumed] to clear.
 */
data class CurrencyUiState(
    val mode: CurrencyPickerMode = CurrencyPickerMode.Loading,
    val query: String = "",
    val allCurrencies: List<Currency> = emptyList(),
    val filteredCurrencies: List<Currency> = emptyList(),
    val selectedCode: String? = null,
    val pendingCode: String? = null,
    val previousSelected: String? = null,
    val errorToast: CurrencyErrorToast? = null,
)

/** Which transient toast to surface after a failed write. */
enum class CurrencyErrorToast { SaveFailed }

/**
 * One-shot navigation signals from the Currency picker. A SharedFlow
 * mirrors the EditExpense + Settings precedent — StateFlow is not the
 * right shape for "fire exactly once on commit."
 */
sealed interface CurrencyPickerEvent {
    /**
     * A successful write completed. Host pops back to Settings and
     * shows the "Currency updated." toast on the previous screen.
     */
    data object NavigateBack : CurrencyPickerEvent
}

/**
 * Pure helper so the filter logic is covered by a plain JVM unit test
 * without a ViewModel. Matches either `code` OR `name`, case-insensitive,
 * trim-first so a trailing space from mobile autocorrect doesn't hide
 * the full list.
 *
 * Extracted as a top-level function — `remember(query) { ... }` in the
 * composable layer calls this same function so the filter behaviour is
 * identical between what the screen renders and what the VM tests pin.
 */
internal fun filterCurrencies(all: List<Currency>, query: String): List<Currency> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return all
    return all.filter { currency ->
        currency.code.contains(trimmed, ignoreCase = true) ||
            currency.name.contains(trimmed, ignoreCase = true)
    }
}

/**
 * ViewModel for scr_crncy001.
 *
 * Observes [SettingsRepository.preferences] to seed `selectedCode` so the
 * list scrolls the current currency into view on open. Row taps commit
 * through [SettingsRepository.setCurrency] with an optimistic
 * `selectedCode` update: on success the SettingsRepository emits a fresh
 * `Data` and the host is told to pop; on failure the row snaps back to
 * `previousSelected` and `errorToast` is set so the screen renders the
 * design-spec message.
 *
 *  - [state] is a hot StateFlow — collectors always see the latest
 *    snapshot.
 *  - [events] uses `extraBufferCapacity = 1` to match the Settings +
 *    EditExpense idiom so `tryEmit` never drops a NavigateBack landing
 *    during a configuration change.
 */
@HiltViewModel
class CurrencyPickerViewModel @Inject constructor(
    private val currencyRepository: CurrencyRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CurrencyUiState())
    val state: StateFlow<CurrencyUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<CurrencyPickerEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<CurrencyPickerEvent> = _events.asSharedFlow()

    init {
        val catalog = currencyRepository.supportedCurrencies()
        _state.update {
            it.copy(
                allCurrencies = catalog,
                filteredCurrencies = catalog,
            )
        }
        viewModelScope.launch {
            settingsRepository.preferences.collect { result ->
                _state.update { current -> projectPreferencesIntoState(current, result) }
            }
        }
    }

    /**
     * User typed into the SearchField. Narrows [CurrencyUiState.filteredCurrencies]
     * in place — a case-insensitive match against code OR name, matching
     * the `st_crncsrch` spec rule. The query itself is kept so the text
     * field stays controlled across recompositions.
     */
    fun onQueryChange(raw: String) {
        _state.update { current ->
            current.copy(
                query = raw,
                filteredCurrencies = filterCurrencies(current.allCurrencies, raw),
            )
        }
    }

    /**
     * User tapped a currency row. Commits optimistically (so the row
     * visibly flips to the new selection immediately) then calls through
     * to [SettingsRepository.setCurrency]. On success the host navigates
     * back via a one-shot [CurrencyPickerEvent.NavigateBack]; on failure
     * the row snaps back and [CurrencyErrorToast.SaveFailed] is surfaced.
     *
     * No-op if the tap is on the already-selected row (tapping your
     * current currency shouldn't fire a write) or while another write
     * is in flight (tap-while-tap is unlikely but shouldn't double-fire
     * the API call).
     */
    fun onCurrencyTap(tappedCode: String) {
        val current = _state.value
        if (current.pendingCode != null) return
        if (current.selectedCode == tappedCode) {
            // Tap-to-commit still fires NavigateBack even when the
            // user re-picks their current currency — the design spec
            // models every row tap as a commit, not a diff.
            _events.tryEmit(CurrencyPickerEvent.NavigateBack)
            return
        }
        val previous = current.selectedCode
        _state.update {
            it.copy(
                selectedCode = tappedCode,
                pendingCode = tappedCode,
                previousSelected = previous,
                errorToast = null,
            )
        }
        viewModelScope.launch {
            when (settingsRepository.setCurrency(tappedCode)) {
                SetCurrencyResult.Success -> {
                    _state.update {
                        it.copy(pendingCode = null, previousSelected = null)
                    }
                    _events.emit(CurrencyPickerEvent.NavigateBack)
                }
                SetCurrencyResult.NetworkError,
                SetCurrencyResult.ServerError,
                -> _state.update {
                    it.copy(
                        selectedCode = previous,
                        pendingCode = null,
                        previousSelected = null,
                        errorToast = CurrencyErrorToast.SaveFailed,
                    )
                }
            }
        }
    }

    /**
     * Screen has rendered the error toast. Clear so a configuration
     * change (rotation, process death restore) doesn't resurrect it.
     */
    fun onErrorConsumed() {
        _state.update { it.copy(errorToast = null) }
    }

    /**
     * User tapped the TopAppBar back arrow (or the system back gesture
     * routed here). Mirrors EditExpense's close path — one-shot event so
     * the host owns the actual pop decision.
     */
    fun onBack() {
        _events.tryEmit(CurrencyPickerEvent.NavigateBack)
    }

    /**
     * Pure reducer. Projects a repository emission into the UI state so
     * the init-time collect is a single assignment.
     *
     *  - Loading -> keep the current selection (null on cold start),
     *    render the picker in [CurrencyPickerMode.Loading] so radios
     *    are indeterminate per the st_crncload spec.
     *  - Data -> hydrate `selectedCode` from preferences.currencyCode
     *    unless the user has already picked optimistically (in which
     *    case `pendingCode != null` is the signal to leave the row be
     *    until the write resolves).
     *  - Error -> leave the currently rendered selection in place. The
     *    Settings screen is where the "settings load failed" story is
     *    told; the picker shouldn't flicker into a half-dressed state.
     */
    private fun projectPreferencesIntoState(
        current: CurrencyUiState,
        result: SettingsResult,
    ): CurrencyUiState = when (result) {
        SettingsResult.Loading -> current.copy(mode = CurrencyPickerMode.Loading)
        is SettingsResult.Data -> {
            if (current.pendingCode != null) {
                // A write is mid-flight — don't clobber the optimistic
                // selection with the repository's just-updated snapshot.
                current.copy(mode = CurrencyPickerMode.Data)
            } else {
                current.copy(
                    mode = CurrencyPickerMode.Data,
                    selectedCode = result.preferences.currencyCode,
                )
            }
        }
        is SettingsResult.Error -> current.copy(mode = CurrencyPickerMode.Data)
    }
}
