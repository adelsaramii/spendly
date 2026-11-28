package com.spendly.android.ui.expenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.expenses.ExpenseListResult
import com.spendly.android.data.expenses.ExpensesRepository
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExpenseListUiState())
    val uiState: StateFlow<ExpenseListUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ExpenseListEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<ExpenseListEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            expensesRepository.expenses().collect { result ->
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
}
