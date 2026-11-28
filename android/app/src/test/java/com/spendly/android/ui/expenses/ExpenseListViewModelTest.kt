package com.spendly.android.ui.expenses

import app.cash.turbine.test
import com.spendly.android.data.expenses.DayLabel
import com.spendly.android.data.expenses.ExpenseListResult
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.data.settings.SetCurrencyResult
import com.spendly.android.data.settings.SettingsRepository
import com.spendly.android.data.settings.SettingsResult
import com.spendly.android.data.settings.UserPreferences
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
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
 * Verifies the ExpenseListViewModel drives its `uiState` StateFlow through
 * Loading -> terminal for each seed of [InMemoryExpensesRepository], and
 * that the one-shot event flow fires on nav intents. Mirrors
 * `DashboardViewModelTest` on purpose; the shape is identical so maintainers
 * only learn one idiom.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseListViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedClock: Clock = Clock.fixed(
        Instant.parse("2026-11-24T12:00:00Z"),
        ZoneId.of("UTC"),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Deterministic in-memory [SettingsRepository] used by every test. Default
     * is USD so legacy row assertions see the fixture value unchanged; AC
     * `ac_df93d254` coverage flips the seed to EUR.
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

    private fun repo(listSeed: InMemoryExpensesRepository.ListSeed) =
        InMemoryExpensesRepository(
            clock = fixedClock,
            initialListSeed = listSeed,
        )

    private fun vm(
        expensesRepository: InMemoryExpensesRepository,
        settingsRepository: SettingsRepository = FakeSettingsRepository(),
    ): ExpenseListViewModel = ExpenseListViewModel(expensesRepository, settingsRepository)

    @Test
    fun `init with default seed emits Loading then Data`() = runTest {
        val sut = vm(repo(InMemoryExpensesRepository.ListSeed.Default))

        sut.uiState.test {
            assertEquals(ExpenseListResult.Loading, awaitItem().result)
            val terminal = awaitItem().result
            assertTrue("Expected Data, got $terminal", terminal is ExpenseListResult.Data)
            val data = terminal as ExpenseListResult.Data
            assertEquals(3, data.groups.size)
            assertEquals(DayLabel.Today, data.groups.first().dayLabel)
            assertTrue(data.groups.first().expenses.isNotEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init with empty seed emits Loading then Empty`() = runTest {
        val sut = vm(repo(InMemoryExpensesRepository.ListSeed.Empty))

        sut.uiState.test {
            assertEquals(ExpenseListResult.Loading, awaitItem().result)
            assertEquals(ExpenseListResult.Empty, awaitItem().result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init with error seed emits Loading then Error`() = runTest {
        val sut = vm(repo(InMemoryExpensesRepository.ListSeed.Error))

        sut.uiState.test {
            assertEquals(ExpenseListResult.Loading, awaitItem().result)
            assertEquals(ExpenseListResult.Error, awaitItem().result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `retry after error resolves to the new terminal`() = runTest {
        val backing = repo(InMemoryExpensesRepository.ListSeed.Error)
        val sut = vm(backing)

        sut.uiState.test {
            assertEquals(ExpenseListResult.Loading, awaitItem().result)
            assertEquals(ExpenseListResult.Error, awaitItem().result)

            backing.listSeed = InMemoryExpensesRepository.ListSeed.Default
            sut.onRetry()

            // StateFlow may conflate the intermediate Loading between the
            // retry's two updates; walk forward until we see the terminal
            // Data, but never any state other than Loading or Data.
            var terminal = awaitItem().result
            while (terminal is ExpenseListResult.Loading) terminal = awaitItem().result
            assertTrue("Expected Data, got $terminal", terminal is ExpenseListResult.Data)
            assertTrue((terminal as ExpenseListResult.Data).groups.isNotEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onExpenseTapped emits EditExpense event with id`() = runTest {
        val sut = vm(repo(InMemoryExpensesRepository.ListSeed.Default))

        sut.events.test {
            sut.onExpenseTapped("exp_123")
            assertEquals(ExpenseListEvent.EditExpense("exp_123"), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onAddExpenseTapped emits AddExpense event`() = runTest {
        val sut = vm(repo(InMemoryExpensesRepository.ListSeed.Default))

        sut.events.test {
            sut.onAddExpenseTapped()
            assertEquals(ExpenseListEvent.AddExpense, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * Pins AC `ac_df93d254` on the Expense List: when the user's currency
     * preference is EUR, every row's `currencyCode` is EUR — not the "USD"
     * the InMemory fixture bakes in. Mirrors the companion check on
     * [DashboardViewModelTest].
     */
    @Test
    fun `given SettingsRepository emits currencyCode EUR, every expense row renders in EUR`() =
        runTest {
            val expenses = repo(InMemoryExpensesRepository.ListSeed.Default)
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
                var terminal = awaitItem().result
                while (terminal !is ExpenseListResult.Data) terminal = awaitItem().result

                val data = terminal
                val allCodes = data.groups.flatMap { it.expenses }.map { it.currencyCode }.toSet()
                assertEquals(
                    "Every row must carry the user's chosen currency",
                    setOf("EUR"),
                    allCodes,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    /**
     * Hot-stream contract: after the list has hydrated at USD, a preference
     * change to GBP must reformat every row on the next emission.
     */
    @Test
    fun `currency change after initial emission reformats every expense row`() = runTest {
        val expenses = repo(InMemoryExpensesRepository.ListSeed.Default)
        val settings = FakeSettingsRepository()
        val sut = vm(expenses, settings)

        sut.uiState.test {
            var terminal = awaitItem().result
            while (terminal !is ExpenseListResult.Data) terminal = awaitItem().result
            val initialCodes = terminal.groups.flatMap { it.expenses }.map { it.currencyCode }.toSet()
            assertEquals(setOf("USD"), initialCodes)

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
            while (
                reformatted !is ExpenseListResult.Data ||
                reformatted.groups.flatMap { it.expenses }.map { it.currencyCode }.any { it != "GBP" }
            ) {
                reformatted = awaitItem().result
            }
            cancelAndIgnoreRemainingEvents()
        }
    }
}
