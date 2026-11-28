package com.spendly.android.data.expenses

import kotlinx.coroutines.flow.Flow

/**
 * Thin boundary the Dashboard calls into.
 *
 * The real implementation (Retrofit + generated OpenAPI client + Room cache)
 * ships with the backend summary endpoint in a follow-up ticket
 * (`task_39zdfyar`). For now [InMemoryExpensesRepository] simulates the five
 * outcomes the design spec enumerates for scr_dashbrd1 so the UI can be built
 * and screenshot-tested end to end without a running server.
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
