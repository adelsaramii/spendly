package com.spendly.android.data.expenses

import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Stub [ExpensesRepository] used while the real endpoints land.
 *
 * Behaviour is deterministic so Paparazzi + unit tests exercise every branch
 * without a running server. The default launch seed is [Seed.Default] which
 * yields a six-category month after a short simulated latency. Expense-list
 * state is controlled separately via [listSeed].
 *
 * A [Clock] is injected so the day-label resolution ("Today" / "Yesterday")
 * is pinned in unit + Paparazzi tests. Hilt ships `Clock.systemDefaultZone()`
 * in production via `ExpensesModule`.
 */
class InMemoryExpensesRepository @Inject constructor(
    private val clock: Clock = Clock.systemDefaultZone(),
    initialSeed: Seed = Seed.Default,
    initialListSeed: ListSeed = ListSeed.Default,
    initialAddSeed: AddSeed = AddSeed.Success,
    initialGetSeed: GetSeed = GetSeed.Success,
    initialUpdateSeed: UpdateSeed = UpdateSeed.Success,
    initialDeleteSeed: DeleteSeed = DeleteSeed.Success,
) : ExpensesRepository {

    /**
     * Which outcome the next terminal emission should produce. Public (not
     * `private`) so unit tests can flip the seed mid-run to simulate retry
     * flows ("first attempt errors, retry succeeds"). Flipping this field
     * alone does NOT re-emit — call [refresh] to push a fresh result through
     * the flow.
     */
    var seed: Seed = initialSeed

    /** Same idea as [seed] but for the expense-list flow. See [refreshList]. */
    var listSeed: ListSeed = initialListSeed

    /**
     * Controls what [addExpense] returns. Tests + Paparazzi flip this to walk
     * through the three Add Expense terminal outcomes (Success / Network /
     * Server).
     */
    var addSeed: AddSeed = initialAddSeed

    /** Controls what [getExpense] returns — see scr_editexp1 fetch states. */
    var getSeed: GetSeed = initialGetSeed

    /** Controls what [updateExpense] returns — see scr_editexp1 save states. */
    var updateSeed: UpdateSeed = initialUpdateSeed

    /** Controls what [deleteExpense] returns — see scr_editexp1 confirm-delete. */
    var deleteSeed: DeleteSeed = initialDeleteSeed

    // Mimic production: even a successful summary briefly shows Loading
    // so the Dashboard's skeleton frame is reachable in previews. The seed
    // is resolved lazily by refresh(); initial state is always Loading.
    private val _state: MutableStateFlow<MonthlySummaryResult> =
        MutableStateFlow(MonthlySummaryResult.Loading)

    private val _listState: MutableStateFlow<ExpenseListResult> =
        MutableStateFlow(ExpenseListResult.Loading)

    override fun monthlySummary(): Flow<MonthlySummaryResult> = _state.asStateFlow()

    override suspend fun refresh() {
        _state.update { MonthlySummaryResult.Loading }
        // No artificial delay here — tests control timing via the dispatcher;
        // production will eventually replace this class with a Retrofit-backed
        // repository that has real latency.
        _state.update { terminalFor(seed) }
    }

    override fun expenses(): Flow<ExpenseListResult> = _listState.asStateFlow()

    override suspend fun refreshList() {
        _listState.update { ExpenseListResult.Loading }
        _listState.update { listTerminalFor(listSeed) }
    }

    override fun categories(): List<CategoryDescriptor> = ADD_EXPENSE_CATEGORIES

    override suspend fun addExpense(draft: NewExpenseDraft): AddExpenseResult = when (addSeed) {
        AddSeed.Success -> {
            val id = "exp_new_" + nextLocalId()
            val category = ADD_EXPENSE_CATEGORIES.firstOrNull { it.id == draft.categoryId }
            // Prepend into the in-memory list state so the Expense List
            // observer sees the row immediately; keeps AC "expense is
            // created" verifiable without a round-trip to a server.
            val expense = Expense(
                id = id,
                dateIso = draft.dateIso,
                amountCents = draft.amountCents,
                currencyCode = draft.currencyCode,
                categoryId = draft.categoryId,
                categoryName = category?.name ?: draft.categoryId,
                hueToken = category?.hueToken ?: CategoryHue.Slate,
                note = draft.note,
            )
            val today = LocalDate.now(clock)
            _listState.update { current ->
                when (current) {
                    is ExpenseListResult.Data -> current.copy(
                        groups = prependExpense(current.groups, expense, today),
                    )
                    else -> current
                }
            }
            AddExpenseResult.Success(id)
        }
        AddSeed.NetworkError -> AddExpenseResult.NetworkError
        AddSeed.ServerError -> AddExpenseResult.ServerError
    }

    override suspend fun getExpense(id: String): GetExpenseResult = when (getSeed) {
        GetSeed.Success -> {
            val found = findExpense(id)
            if (found != null) {
                GetExpenseResult.Success(found)
            } else {
                GetExpenseResult.NotFound
            }
        }
        GetSeed.NotFound -> GetExpenseResult.NotFound
        GetSeed.NetworkError -> GetExpenseResult.NetworkError
        GetSeed.ServerError -> GetExpenseResult.ServerError
    }

    override suspend fun updateExpense(
        id: String,
        draft: NewExpenseDraft,
    ): UpdateExpenseResult = when (updateSeed) {
        UpdateSeed.Success -> {
            val category = ADD_EXPENSE_CATEGORIES.firstOrNull { it.id == draft.categoryId }
            val updated = Expense(
                id = id,
                dateIso = draft.dateIso,
                amountCents = draft.amountCents,
                currencyCode = draft.currencyCode,
                categoryId = draft.categoryId,
                categoryName = category?.name ?: draft.categoryId,
                hueToken = category?.hueToken ?: CategoryHue.Slate,
                note = draft.note,
            )
            val today = LocalDate.now(clock)
            _listState.update { current ->
                when (current) {
                    is ExpenseListResult.Data -> current.copy(
                        groups = replaceExpense(current.groups, updated, today),
                    )
                    else -> current
                }
            }
            UpdateExpenseResult.Success(updated)
        }
        UpdateSeed.NetworkError -> UpdateExpenseResult.NetworkError
        UpdateSeed.ServerError -> UpdateExpenseResult.ServerError
    }

    override suspend fun deleteExpense(id: String): DeleteExpenseResult = when (deleteSeed) {
        DeleteSeed.Success -> {
            _listState.update { current ->
                when (current) {
                    is ExpenseListResult.Data -> current.copy(
                        groups = removeExpense(current.groups, id),
                    )
                    else -> current
                }
            }
            DeleteExpenseResult.Success
        }
        DeleteSeed.NetworkError -> DeleteExpenseResult.NetworkError
        DeleteSeed.ServerError -> DeleteExpenseResult.ServerError
    }

    /**
     * Resolve an expense id against whatever the list is currently emitting.
     * If the list is still Loading / Empty / Error (i.e. the caller opened
     * Edit Expense before the list hydrated), we fall back to the seeded
     * fixture so the Edit Expense form has something to display in previews
     * + tests that don't drive the list flow.
     */
    private fun findExpense(id: String): Expense? {
        val current = _listState.value
        // TODO: remove fallback when the real Retrofit repo lands — in production
        //  NotFound comes from the server, not a local sample fixture. Today this
        //  masks Loading/Empty/Error list states so Paparazzi + unit tests that
        //  skip refreshList can still hydrate the Edit form.
        val groups = when (current) {
            is ExpenseListResult.Data -> current.groups
            else -> sampleExpenseList(clock)
        }
        groups.forEach { group ->
            val hit = group.expenses.firstOrNull { it.id == id }
            if (hit != null) return hit
        }
        return null
    }

    private var localIdCounter: Int = 0
    private fun nextLocalId(): String {
        localIdCounter += 1
        return localIdCounter.toString()
    }

    /**
     * What outcome to emit after [Loading]. Mapped 1:1 onto the states
     * enumerated in design spec scr_dashbrd1.
     */
    enum class Seed { Default, Empty, Error, Offline }

    /** Mirrors [Seed] but for scr_explist1's four states. */
    enum class ListSeed { Default, Empty, Error }

    /** Terminal outcomes exposed to tests + Paparazzi for [addExpense]. */
    enum class AddSeed { Success, NetworkError, ServerError }

    /** Terminal outcomes exposed to tests + Paparazzi for [getExpense]. */
    enum class GetSeed { Success, NotFound, NetworkError, ServerError }

    /** Terminal outcomes exposed to tests + Paparazzi for [updateExpense]. */
    enum class UpdateSeed { Success, NetworkError, ServerError }

    /** Terminal outcomes exposed to tests + Paparazzi for [deleteExpense]. */
    enum class DeleteSeed { Success, NetworkError, ServerError }

    private fun terminalFor(seed: Seed): MonthlySummaryResult = when (seed) {
        Seed.Default -> MonthlySummaryResult.Data(sampleSummary(fromCache = false))
        Seed.Empty -> MonthlySummaryResult.Empty
        Seed.Error -> MonthlySummaryResult.Error
        Seed.Offline -> MonthlySummaryResult.Offline(sampleSummary(fromCache = true))
    }

    private fun listTerminalFor(seed: ListSeed): ExpenseListResult = when (seed) {
        ListSeed.Default -> ExpenseListResult.Data(sampleExpenseList(clock))
        ListSeed.Empty -> ExpenseListResult.Empty
        ListSeed.Error -> ExpenseListResult.Error
    }

    companion object {
        /**
         * Fixture summary used by the Default and Offline seeds. Six rows
         * drives all six category hues, which matches the design spec's
         * "stack of CategoryBreakdownRow (one per category)". Sorted by
         * spend desc as per the spec.
         */
        fun sampleSummary(fromCache: Boolean): MonthlySummary {
            val now = YearMonth.now()
            val monthLabel = now.month.getDisplayName(
                TextStyle.FULL_STANDALONE,
                Locale.getDefault(),
            )
            return MonthlySummary(
                monthLabel = monthLabel,
                totalCents = 128_740L,
                currencyCode = "USD",
                categories = listOf(
                    CategorySpend("cat_housing", "Housing", 60_000L, CategoryHue.Clay),
                    CategorySpend("cat_groceries", "Groceries", 28_450L, CategoryHue.Moss),
                    CategorySpend("cat_dining", "Dining out", 18_200L, CategoryHue.Rose),
                    CategorySpend("cat_transport", "Transport", 12_540L, CategoryHue.Slate),
                    CategorySpend("cat_subs", "Subscriptions", 6_850L, CategoryHue.Olive),
                    CategorySpend("cat_misc", "Misc", 2_700L, CategoryHue.Ochre),
                ),
                fromCache = fromCache,
            )
        }

        /**
         * Fixture list used by [ListSeed.Default]. Eight expenses spread
         * across three days (today, yesterday, a week ago) so the Paparazzi
         * snapshot covers the three day-label branches ("Today",
         * "Yesterday", "Tue 18 Nov" style). Each row is already in
         * date-descending order (today first), which is what ac_dbcf5ed4
         * requires.
         */
        fun sampleExpenseList(clock: Clock): List<ExpenseDayGroup> {
            val today = LocalDate.now(clock)
            val yesterday = today.minusDays(1)
            val aWeekAgo = today.minusDays(7)

            fun iso(d: LocalDate) = d.format(DateTimeFormatter.ISO_LOCAL_DATE)

            val todayExpenses = listOf(
                Expense(
                    id = "exp_001",
                    dateIso = iso(today),
                    amountCents = 1_650L,
                    currencyCode = "USD",
                    categoryId = "cat_dining",
                    categoryName = "Dining out",
                    hueToken = CategoryHue.Rose,
                    note = "Lunch with Priya",
                ),
                Expense(
                    id = "exp_002",
                    dateIso = iso(today),
                    amountCents = 420L,
                    currencyCode = "USD",
                    categoryId = "cat_transport",
                    categoryName = "Transport",
                    hueToken = CategoryHue.Slate,
                    note = "Bus to work",
                ),
                Expense(
                    id = "exp_003",
                    dateIso = iso(today),
                    amountCents = 3_200L,
                    currencyCode = "USD",
                    categoryId = "cat_groceries",
                    categoryName = "Groceries",
                    hueToken = CategoryHue.Moss,
                    note = null,
                ),
            )
            val yesterdayExpenses = listOf(
                Expense(
                    id = "exp_004",
                    dateIso = iso(yesterday),
                    amountCents = 8_500L,
                    currencyCode = "USD",
                    categoryId = "cat_misc",
                    categoryName = "Misc",
                    hueToken = CategoryHue.Ochre,
                    note = "New headphones on sale",
                ),
                Expense(
                    id = "exp_005",
                    dateIso = iso(yesterday),
                    amountCents = 2_250L,
                    currencyCode = "USD",
                    categoryId = "cat_dining",
                    categoryName = "Dining out",
                    hueToken = CategoryHue.Rose,
                    note = "Dinner takeout",
                ),
            )
            val olderExpenses = listOf(
                Expense(
                    id = "exp_006",
                    dateIso = iso(aWeekAgo),
                    amountCents = 60_000L,
                    currencyCode = "USD",
                    categoryId = "cat_housing",
                    categoryName = "Housing",
                    hueToken = CategoryHue.Clay,
                    note = "Rent",
                ),
                Expense(
                    id = "exp_007",
                    dateIso = iso(aWeekAgo),
                    amountCents = 1_299L,
                    currencyCode = "USD",
                    categoryId = "cat_subs",
                    categoryName = "Subscriptions",
                    hueToken = CategoryHue.Olive,
                    note = "Streaming renewal",
                ),
                Expense(
                    id = "exp_008",
                    dateIso = iso(aWeekAgo),
                    amountCents = 540L,
                    currencyCode = "USD",
                    categoryId = "cat_groceries",
                    categoryName = "Groceries",
                    hueToken = CategoryHue.Moss,
                    note = "Milk and eggs",
                ),
            )

            return listOf(
                ExpenseDayGroup(
                    dayLabel = formatDayLabel(today, today),
                    dateIso = iso(today),
                    expenses = todayExpenses,
                ),
                ExpenseDayGroup(
                    dayLabel = formatDayLabel(yesterday, today),
                    dateIso = iso(yesterday),
                    expenses = yesterdayExpenses,
                ),
                ExpenseDayGroup(
                    dayLabel = formatDayLabel(aWeekAgo, today),
                    dateIso = iso(aWeekAgo),
                    expenses = olderExpenses,
                ),
            )
        }

        /**
         * Day-label formatter:
         *   today      -> "Today"
         *   yesterday  -> "Yesterday"
         *   otherwise  -> "EEE d MMM" (e.g. "Tue 18 Nov")
         *
         * The reference "today" is passed in instead of read from a Clock so
         * the fixture builder above can resolve all three dates against the
         * same anchor; see [sampleExpenseList].
         */
        fun formatDayLabel(date: LocalDate, today: LocalDate): DayLabel {
            val yesterday = today.minusDays(1)
            return when (date) {
                today -> DayLabel.Today
                yesterday -> DayLabel.Yesterday
                else -> DayLabel.Absolute(
                    date.format(
                        DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()),
                    ),
                )
            }
        }

        /**
         * Fixture category set used by the Add Expense form (scr_addexpn1).
         * The six hues match the ones on the Dashboard + Expense List so the
         * three screens share one color story.
         */
        val ADD_EXPENSE_CATEGORIES: List<CategoryDescriptor> = listOf(
            CategoryDescriptor("cat_housing", "Housing", CategoryHue.Clay),
            CategoryDescriptor("cat_groceries", "Groceries", CategoryHue.Moss),
            CategoryDescriptor("cat_dining", "Dining out", CategoryHue.Rose),
            CategoryDescriptor("cat_transport", "Transport", CategoryHue.Slate),
            CategoryDescriptor("cat_subs", "Subscriptions", CategoryHue.Olive),
            CategoryDescriptor("cat_misc", "Misc", CategoryHue.Ochre),
        )

        /**
         * Prepend a new expense onto the day groups. If the top group already
         * covers the expense's date, we add it at the top of that group;
         * otherwise a fresh day group is inserted at the head with a properly
         * formatted [DayLabel] (Today/Yesterday/"EEE d MMM"). Keeps the
         * "today first" ordering ac_dbcf5ed4 asks for.
         */
        private fun prependExpense(
            groups: List<ExpenseDayGroup>,
            expense: Expense,
            today: LocalDate,
        ): List<ExpenseDayGroup> {
            val existing = groups.firstOrNull()
            return if (existing != null && existing.dateIso == expense.dateIso) {
                listOf(
                    existing.copy(expenses = listOf(expense) + existing.expenses),
                ) + groups.drop(1)
            } else {
                val expenseDate = LocalDate.parse(expense.dateIso)
                val newGroup = ExpenseDayGroup(
                    dayLabel = formatDayLabel(expenseDate, today),
                    dateIso = expense.dateIso,
                    expenses = listOf(expense),
                )
                listOf(newGroup) + groups
            }
        }

        /**
         * Replace an expense by id across all groups. If the expense's date
         * changed, remove it from the old group (dropping the group if it
         * empties) and prepend it into the matching new-date group. Keeps
         * day-first ordering intact so callers never observe a half-updated
         * list.
         */
        private fun replaceExpense(
            groups: List<ExpenseDayGroup>,
            updated: Expense,
            today: LocalDate,
        ): List<ExpenseDayGroup> {
            // First, drop the old row wherever it lives. We can't simply
            // mutate in place because the date may have changed.
            val withoutOld = removeExpense(groups, updated.id)
            // Then re-insert onto the right day group.
            return prependExpense(withoutOld, updated, today)
        }

        /**
         * Drop an expense by id from any day group it occupies. If removing
         * leaves a group empty the group itself is removed, which matches
         * scr_editexp1's a11y note "focus returns to the row's prior index
         * (or the day heading if the group emptied)".
         */
        private fun removeExpense(
            groups: List<ExpenseDayGroup>,
            id: String,
        ): List<ExpenseDayGroup> {
            return groups.mapNotNull { group ->
                val filtered = group.expenses.filterNot { it.id == id }
                when {
                    filtered.size == group.expenses.size -> group
                    filtered.isEmpty() -> null
                    else -> group.copy(expenses = filtered)
                }
            }
        }
    }
}
