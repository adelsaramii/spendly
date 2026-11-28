package com.spendly.android.data.expenses

import kotlinx.coroutines.flow.Flow

/**
 * Thin boundary the Dashboard and Expense List call into.
 *
 * The real implementation (Retrofit + generated OpenAPI client + Room cache)
 * ships with the backend endpoints in a follow-up ticket
 * (`task_39zdfyar`). For now [InMemoryExpensesRepository] simulates the states
 * each screen's design spec enumerates so UIs can be built and
 * screenshot-tested end to end without a running server.
 */
interface ExpensesRepository {
    /**
     * Current-month summary as a hot stream. Collectors receive [MonthlySummaryResult.Loading]
     * first, then the terminal outcome. On [refresh] the flow re-emits
     * [MonthlySummaryResult.Loading] and then the fresh outcome.
     */
    fun monthlySummary(): Flow<MonthlySummaryResult>

    /** Trigger a background refresh. Observers of [monthlySummary] see the new result. */
    suspend fun refresh()

    /**
     * Day-grouped expense list as a hot stream. Collectors receive
     * [ExpenseListResult.Loading] first, then the terminal outcome. On
     * [refreshList] the flow re-emits Loading and then the fresh outcome.
     *
     * The repository (not the ViewModel) owns the day-grouping and label
     * resolution against its injected [java.time.Clock] — this keeps the
     * ViewModel dumb and the "Today" / "Yesterday" labels deterministic in
     * tests.
     */
    fun expenses(): Flow<ExpenseListResult>

    /** Trigger a background refresh of the expense list. */
    suspend fun refreshList()
}

/**
 * Terminal outcomes the Dashboard renders. One sealed interface keeps the
 * ViewModel's state collapse to a single `when` with exhaustive branches.
 */
sealed interface MonthlySummaryResult {
    /** First emission before any data lands. */
    data object Loading : MonthlySummaryResult

    /** Server returned a month with at least one expense. */
    data class Data(val summary: MonthlySummary) : MonthlySummaryResult

    /** Server returned an empty month collection. */
    data object Empty : MonthlySummaryResult

    /** Fetch rejected after retries. */
    data object Error : MonthlySummaryResult

    /**
     * Network unreachable but a cached snapshot was available. The carried
     * [summary] has `fromCache = true`.
     */
    data class Offline(val summary: MonthlySummary) : MonthlySummaryResult
}

/**
 * Terminal outcomes the Expense List renders. Mirrors the four states
 * enumerated in design spec scr_explist1 (default/loading/empty/error).
 */
sealed interface ExpenseListResult {
    data object Loading : ExpenseListResult
    data class Data(val groups: List<ExpenseDayGroup>) : ExpenseListResult
    data object Empty : ExpenseListResult
    data object Error : ExpenseListResult
}
