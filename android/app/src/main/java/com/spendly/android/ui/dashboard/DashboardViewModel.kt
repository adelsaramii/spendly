package com.spendly.android.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.expenses.ExpensesRepository
import com.spendly.android.data.expenses.MonthlySummaryResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val _events = Channel<DashboardEvent>(Channel.BUFFERED)
    val events: Flow<DashboardEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            expensesRepository.monthlySummary().collect { result ->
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
        viewModelScope.launch { _events.send(DashboardEvent.AddExpense) }
    }

    /** User tapped the settings cog in the top app bar. */
    fun onSettingsTapped() {
        viewModelScope.launch { _events.send(DashboardEvent.Settings) }
    }
}
