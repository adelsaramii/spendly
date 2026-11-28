package com.spendly.android.data.expenses

import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Stub [ExpensesRepository] used while the real `/summary` endpoint lands.
 *
 * Behaviour is deterministic so Paparazzi + unit tests exercise every branch
 * without a running server. The default launch seed is [Seed.Default] which
 * yields a six-category month after a short simulated latency.
 *
 * To drive a different state in tests, inject a seeded instance:
 * ```
 * val repo = InMemoryExpensesRepository(initialSeed = Seed.Empty)
 * ```
 * Hilt's default binding uses [Seed.Default] — see `ExpensesModule`.
 */
@Singleton
class InMemoryExpensesRepository @Inject constructor(
    initialSeed: Seed = Seed.Default,
) : ExpensesRepository {

    /**
     * Which outcome the next terminal emission should produce. Public (not
     * `private`) so unit tests can flip the seed mid-run to simulate retry
     * flows ("first attempt errors, retry succeeds"). Flipping this field
     * alone does NOT re-emit — call [refresh] to push a fresh result through
     * the flow.
     */
    var seed: Seed = initialSeed

    private val _state: MutableStateFlow<MonthlySummaryResult> =
        MutableStateFlow(initialEmission(initialSeed))

    override fun monthlySummary(): Flow<MonthlySummaryResult> = _state.asStateFlow()

    override suspend fun refresh() {
        _state.update { MonthlySummaryResult.Loading }
        // No artificial delay here — tests control timing via the dispatcher;
        // production will eventually replace this class with a Retrofit-backed
        // repository that has real latency.
        _state.update { terminalFor(seed) }
    }

    /**
     * What outcome to emit after [Loading]. Mapped 1:1 onto the states
     * enumerated in design spec scr_dashbrd1.
     */
    enum class Seed { Default, Empty, Error, Offline }

    private fun initialEmission(seed: Seed): MonthlySummaryResult =
        // Mimic production: even a successful summary briefly shows Loading
        // so the Dashboard's skeleton frame is reachable in previews.
        // For tests that need an immediately-terminal result, the test
        // constructs the Data/Empty/... branch directly on the StateFlow.
        MonthlySummaryResult.Loading.also { _ ->
            // seed resolved lazily by refresh(); initial state is Loading
            @Suppress("UNUSED_EXPRESSION") seed
        }

    private fun terminalFor(seed: Seed): MonthlySummaryResult = when (seed) {
        Seed.Default -> MonthlySummaryResult.Data(sampleSummary(fromCache = false))
        Seed.Empty -> MonthlySummaryResult.Empty
        Seed.Error -> MonthlySummaryResult.Error
        Seed.Offline -> MonthlySummaryResult.Offline(sampleSummary(fromCache = true))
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
                    CategorySpend("cat_groceries", "Groceries", 28_450L, CategoryHue.Sage),
                    CategorySpend("cat_dining", "Dining out", 18_200L, CategoryHue.Rose),
                    CategorySpend("cat_transport", "Transport", 12_540L, CategoryHue.Sky),
                    CategorySpend("cat_subs", "Subscriptions", 6_850L, CategoryHue.Lilac),
                    CategorySpend("cat_misc", "Misc", 2_700L, CategoryHue.Ochre),
                ),
                fromCache = fromCache,
            )
        }
    }
}
