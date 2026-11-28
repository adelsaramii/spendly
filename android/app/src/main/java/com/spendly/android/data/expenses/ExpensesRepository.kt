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

    /**
     * Static-ish list of categories used by the Add Expense form's chip grid
     * (scr_addexpn1). Synchronous because the six-category set is bundled
     * with the client; the real implementation keeps this shape and adopts a
     * local DB row set once categories become user-editable.
     */
    fun categories(): List<CategoryDescriptor>

    /**
     * Persist a new expense. On [AddExpenseResult.Success], the row is
     * prepended to the in-memory expense list so any active observer of
     * [expenses] sees it without an explicit refresh — matches the
     * "expense is created" AC on scr_addexpn1.
     */
    suspend fun addExpense(draft: NewExpenseDraft): AddExpenseResult

    /**
     * Fetch a single expense by id. Used by Edit Expense (scr_editexp1) to
     * pre-populate the form. Returns one of the [GetExpenseResult] variants
     * so the ViewModel can distinguish "still loading" vs "not found" vs
     * "network failure" without tri-stating on `null`.
     */
    suspend fun getExpense(id: String): GetExpenseResult

    /**
     * Persist updates to an existing expense. On [UpdateExpenseResult.Success]
     * the in-memory expense list row is replaced in place so any active
     * observer of [expenses] sees the change without an explicit refresh.
     */
    suspend fun updateExpense(id: String, draft: NewExpenseDraft): UpdateExpenseResult

    /**
     * Permanently remove an expense. On [DeleteExpenseResult.Success] the
     * row is dropped from the in-memory list (and its parent day group is
     * removed too if it was the last one) so any active observer of
     * [expenses] sees the change without an explicit refresh.
     */
    suspend fun deleteExpense(id: String): DeleteExpenseResult
}

/** Form payload the Add Expense screen (scr_addexpn1) submits. */
data class NewExpenseDraft(
    val amountCents: Long,
    val currencyCode: String,
    val categoryId: String,
    /** ISO-8601 `LocalDate` string ("YYYY-MM-DD"). */
    val dateIso: String,
    val note: String?,
)

/**
 * Metadata for one entry in the Add Expense form's chip grid. The hue mirrors
 * the hue already carried on each existing expense so the grid matches the
 * Dashboard + Expense List color story.
 */
data class CategoryDescriptor(
    val id: String,
    val name: String,
    val hueToken: CategoryHue,
)

/** Terminal outcomes for [ExpensesRepository.addExpense]. */
sealed interface AddExpenseResult {
    data class Success(val id: String) : AddExpenseResult
    data object NetworkError : AddExpenseResult
    data object ServerError : AddExpenseResult
}

/** Terminal outcomes for [ExpensesRepository.getExpense]. */
sealed interface GetExpenseResult {
    data class Success(val expense: Expense) : GetExpenseResult
    data object NotFound : GetExpenseResult
    data object NetworkError : GetExpenseResult
    data object ServerError : GetExpenseResult
}

/** Terminal outcomes for [ExpensesRepository.updateExpense]. */
sealed interface UpdateExpenseResult {
    data class Success(val expense: Expense) : UpdateExpenseResult
    data object NetworkError : UpdateExpenseResult
    data object ServerError : UpdateExpenseResult
}

/** Terminal outcomes for [ExpensesRepository.deleteExpense]. */
sealed interface DeleteExpenseResult {
    data object Success : DeleteExpenseResult
    data object NetworkError : DeleteExpenseResult
    data object ServerError : DeleteExpenseResult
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
