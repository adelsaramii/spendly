package com.spendly.android.ui.dashboard

import app.cash.turbine.test
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.data.expenses.MonthlySummaryResult
import com.spendly.android.data.settings.SetCurrencyResult
import com.spendly.android.data.settings.SettingsRepository
import com.spendly.android.data.settings.SettingsResult
import com.spendly.android.data.settings.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Verifies the DashboardViewModel drives the single `uiState` StateFlow through
 * the exact Loading -> terminal cycle each seed of [InMemoryExpensesRepository]
 * dictates. Uses Turbine on the live StateFlow so we assert the full emission
 * sequence, not just the resting value.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Deterministic in-memory [SettingsRepository] used by every test. The
     * backing flow is seeded to USD so legacy tests see the same fixture
     * [InMemoryExpensesRepository.sampleSummary] bakes in; AC `ac_df93d254`
     * coverage flips the seed to EUR and asserts the Dashboard reformats.
     */
    private class FakeSettingsRepository(
        initial: SettingsResult = SettingsResult.Data(
            UserPreferences(
                email = "demo@spendly.app",
                currencyCode = "USD",
                appVersion = "1.0.0",
            ),
        ),
    ) : SettingsRepository {
        private val _state = MutableStateFlow(initial)
        override val preferences: StateFlow<SettingsResult> = _state.asStateFlow()
        override suspend fun refresh() { /* unused */ }
        override suspend fun setCurrency(code: String): SetCurrencyResult =
            SetCurrencyResult.Success
        fun emit(result: SettingsResult) { _state.update { result } }
    }

    private fun vm(
        expensesRepository: InMemoryExpensesRepository,
        settingsRepository: SettingsRepository = FakeSettingsRepository(),
    ): DashboardViewModel = DashboardViewModel(expensesRepository, settingsRepository)

    @Test
    fun `init with default seed emits Loading then Data`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Default)
        val sut = vm(repo)

        sut.uiState.test {
            // First emission from the StateFlow is always Loading (initial value).
            assertEquals(MonthlySummaryResult.Loading, awaitItem().result)
            // After the init refresh completes, the next terminal arrives.
            val terminal = awaitItem().result
            assertTrue("Expected Data, got $terminal", terminal is MonthlySummaryResult.Data)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init with empty seed emits Loading then Empty`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Empty)
        val sut = vm(repo)

        sut.uiState.test {
            assertEquals(MonthlySummaryResult.Loading, awaitItem().result)
            assertEquals(MonthlySummaryResult.Empty, awaitItem().result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init with error seed emits Loading then Error`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Error)
        val sut = vm(repo)

        sut.uiState.test {
            assertEquals(MonthlySummaryResult.Loading, awaitItem().result)
            assertEquals(MonthlySummaryResult.Error, awaitItem().result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init with offline seed emits Loading then Offline`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Offline)
        val sut = vm(repo)

        sut.uiState.test {
            assertEquals(MonthlySummaryResult.Loading, awaitItem().result)
            val terminal = awaitItem().result
            assertTrue("Expected Offline, got $terminal", terminal is MonthlySummaryResult.Offline)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `retry after error resolves to the new terminal`() = runTest {
        // Error first; flip the seed to Default and retry — the resting
        // uiState must land on Data. This is the retry-after-error guarantee
        // the ErrorState's "Try again" CTA depends on.
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Error)
        val sut = vm(repo)

        sut.uiState.test {
            var current = awaitItem().result
            while (current != MonthlySummaryResult.Error) current = awaitItem().result

            repo.seed = InMemoryExpensesRepository.Seed.Default
            sut.onRetry()

            // Walk the emissions until we land on Data; we may or may not see
            // Loading depending on StateFlow conflation.
            var terminal = awaitItem().result
            while (terminal !is MonthlySummaryResult.Data) terminal = awaitItem().result
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onAddExpenseTapped emits AddExpense event`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Empty)
        val sut = vm(repo)

        sut.events.test {
            sut.onAddExpenseTapped()
            assertEquals(DashboardEvent.AddExpense, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onSettingsTapped emits Settings event`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Empty)
        val sut = vm(repo)

        sut.events.test {
            sut.onSettingsTapped()
            assertEquals(DashboardEvent.Settings, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * Pins AC `ac_df93d254` ("amounts displayed in new currency"). The
     * InMemory expenses fixture hardcodes `"USD"` on every row, so the
     * DashboardViewModel must project the user's preference over the
     * summary before it emits. Without the VM projection this test
     * observes USD and fails — which is exactly the regression guard
     * the CQ reviewer asked for.
     */
    @Test
    fun `given SettingsRepository emits currencyCode EUR, dashboard summary renders in EUR`() =
        runTest {
            val expenses =
                InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Default)
            val settings = FakeSettingsRepository(
                initial = SettingsResult.Data(
                    UserPreferences(
                        email = "demo@spendly.app",
                        currencyCode = "EUR",
                        appVersion = "1.0.0",
                    ),
                ),
            )
            val sut = vm(expenses, settings)

            sut.uiState.test {
                // Walk forward until we observe a Data terminal — StateFlow may
                // conflate intermediate Loading frames.
                var terminal = awaitItem().result
                while (terminal !is MonthlySummaryResult.Data) terminal = awaitItem().result

                val data = terminal
                assertEquals(
                    "Dashboard summary must carry the user's chosen currency",
                    "EUR",
                    data.summary.currencyCode,
                )
                assertTrue(
                    "Summary must still have the fixture's categories",
                    data.summary.categories.isNotEmpty(),
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    /**
     * Companion to the EUR assertion above: when the user later picks a
     * different currency the already-emitted summary must reformat. Pins
     * the hot-stream contract — the VM observes `preferences` and re-emits
     * on every change — not just the cold path.
     */
    @Test
    fun `currency change after initial emission reformats the dashboard summary`() = runTest {
        val expenses =
            InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Default)
        val settings = FakeSettingsRepository()
        val sut = vm(expenses, settings)

        sut.uiState.test {
            // Hydrate to USD first.
            var terminal = awaitItem().result
            while (terminal !is MonthlySummaryResult.Data) terminal = awaitItem().result
            assertEquals("USD", terminal.summary.currencyCode)

            // User picks GBP in the picker.
            settings.emit(
                SettingsResult.Data(
                    UserPreferences(
                        email = "demo@spendly.app",
                        currencyCode = "GBP",
                        appVersion = "1.0.0",
                    ),
                ),
            )

            var reformatted = awaitItem().result
            while (reformatted !is MonthlySummaryResult.Data ||
                reformatted.summary.currencyCode != "GBP"
            ) {
                reformatted = awaitItem().result
            }
            cancelAndIgnoreRemainingEvents()
        }
    }
}
