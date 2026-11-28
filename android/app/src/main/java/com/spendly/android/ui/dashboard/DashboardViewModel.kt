package com.spendly.android.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.expenses.ExpensesRepository
import com.spendly.android.data.expenses.MonthlySummary
import com.spendly.android.data.expenses.MonthlySummaryResult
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Snapshot of the single piece of state the Dashboard renders: the current
 * terminal outcome from the repository. The composable renders a Loading
 * skeleton until the repository emits a terminal branch.
 */
data class DashboardUiState(
    val result: MonthlySummaryResult = MonthlySummaryResult.Loading,
)

/** One-shot navigation signals from the Dashboard. */
sealed interface DashboardEvent {
    data object AddExpense : DashboardEvent
    data object Settings : DashboardEvent
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val expensesRepository: ExpensesRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<DashboardEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<DashboardEvent> = _events.asSharedFlow()

    init {
        // Combine the expenses summary with the user's currency preference so
        // the dashboard always renders amounts in the currently selected
        // currency (AC ac_df93d254: "amounts displayed in new currency").
        // The InMemory fixture seeds every row with "USD" — projecting the
        // preference at the VM boundary keeps the render honest without
        // mutating the data layer's fixture.
        viewModelScope.launch {
            combine(
                expensesRepository.monthlySummary(),
                settingsRepository.preferences,
            ) { summary, prefs ->
                projectCurrencyOverSummary(summary, prefs)
            }.collect { result ->
                _uiState.update { it.copy(result = result) }
            }
        }
        viewModelScope.launch { expensesRepository.refresh() }
    }

    /** User tapped "Try again" on the error state. */
    fun onRetry() {
        viewModelScope.launch { expensesRepository.refresh() }
    }

    /** User tapped the FAB. */
    fun onAddExpenseTapped() {
        _events.tryEmit(DashboardEvent.AddExpense)
    }

    /** User tapped the settings cog in the top app bar. */
    fun onSettingsTapped() {
        _events.tryEmit(DashboardEvent.Settings)
    }

    private companion object {
        /**
         * Resolve the user's currency code from the SettingsRepository emission,
         * falling back to USD when the preference stream is still Loading or
         * in Error. USD mirrors [data.settings.InMemorySettingsRepository.DEFAULT_PREFERENCES]
         * so the pre-hydration frame renders the same thing the data layer
         * would eventually emit.
         */
        private fun currencyFromPreferences(prefs: SettingsResult): String = when (prefs) {
            is SettingsResult.Data -> prefs.preferences.currencyCode
            SettingsResult.Loading,
            is SettingsResult.Error,
            -> "USD"
        }

        /**
         * Project the user's currency preference over a repository-emitted
         * summary result so the Dashboard renders in the right currency on
         * every emission — including the fixture rows seeded with "USD".
         * Non-Data branches pass through untouched (nothing to override).
         */
        private fun projectCurrencyOverSummary(
            result: MonthlySummaryResult,
            prefs: SettingsResult,
        ): MonthlySummaryResult {
            val code = currencyFromPreferences(prefs)
            return when (result) {
                is MonthlySummaryResult.Data ->
                    MonthlySummaryResult.Data(overrideCurrency(result.summary, code))
                is MonthlySummaryResult.Offline ->
                    MonthlySummaryResult.Offline(overrideCurrency(result.summary, code))
                MonthlySummaryResult.Loading,
                MonthlySummaryResult.Empty,
                MonthlySummaryResult.Error,
                -> result
            }
        }

        private fun overrideCurrency(summary: MonthlySummary, code: String): MonthlySummary {
            if (summary.currencyCode == code) return summary
            return summary.copy(currencyCode = code)
        }
    }
}
