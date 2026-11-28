package com.spendly.android.ui.expenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.expenses.ExpenseListResult
import com.spendly.android.data.expenses.ExpensesRepository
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
 * Snapshot of the single piece of state the Expense List renders. Mirrors
 * [DashboardUiState] on purpose — the shape is identical so maintainers only
 * learn one idiom.
 */
data class ExpenseListUiState(
    val result: ExpenseListResult = ExpenseListResult.Loading,
)

/** One-shot navigation signals from scr_explist1. */
sealed interface ExpenseListEvent {
    data class EditExpense(val expenseId: String) : ExpenseListEvent
    data object AddExpense : ExpenseListEvent
}

@HiltViewModel
class ExpenseListViewModel @Inject constructor(
    private val expensesRepository: ExpensesRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExpenseListUiState())
    val uiState: StateFlow<ExpenseListUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ExpenseListEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<ExpenseListEvent> = _events.asSharedFlow()

    init {
        // Combine the expense list with the user's currency preference so
        // every row renders in the currently selected currency (AC ac_df93d254:
        // "amounts displayed in new currency"). The InMemory fixture seeds
        // every row with "USD" — projecting the preference at the VM
        // boundary keeps the render honest without mutating the data layer.
        viewModelScope.launch {
            combine(
                expensesRepository.expenses(),
                settingsRepository.preferences,
            ) { list, prefs ->
                projectCurrencyOverList(list, prefs)
            }.collect { result ->
                _uiState.update { it.copy(result = result) }
            }
        }
        viewModelScope.launch { expensesRepository.refreshList() }
    }

    /** User tapped "Try again" on the error state. */
    fun onRetry() {
        viewModelScope.launch { expensesRepository.refreshList() }
    }

    /** User tapped an expense row — route to Edit Expense. */
    fun onExpenseTapped(id: String) {
        _events.tryEmit(ExpenseListEvent.EditExpense(id))
    }

    /** User tapped the FAB. */
    fun onAddExpenseTapped() {
        _events.tryEmit(ExpenseListEvent.AddExpense)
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
         * Project the user's currency preference over the repository-emitted
         * expense list so each row renders in the currently selected currency.
         * Non-Data branches pass through untouched.
         */
        private fun projectCurrencyOverList(
            result: ExpenseListResult,
            prefs: SettingsResult,
        ): ExpenseListResult {
            if (result !is ExpenseListResult.Data) return result
            val code = currencyFromPreferences(prefs)
            val overridden = result.groups.map { group ->
                group.copy(
                    expenses = group.expenses.map { expense ->
                        if (expense.currencyCode == code) expense
                        else expense.copy(currencyCode = code)
                    },
                )
            }
            return ExpenseListResult.Data(overridden)
        }
    }
}
