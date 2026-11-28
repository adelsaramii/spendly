package com.spendly.android.ui.expenses

import app.cash.turbine.test
import com.spendly.android.data.expenses.DayLabel
import com.spendly.android.data.expenses.ExpenseListResult
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private fun repo(listSeed: InMemoryExpensesRepository.ListSeed) =
        InMemoryExpensesRepository(
            clock = fixedClock,
            initialListSeed = listSeed,
        )

    @Test
    fun `init with default seed emits Loading then Data`() = runTest {
        val vm = ExpenseListViewModel(repo(InMemoryExpensesRepository.ListSeed.Default))

        vm.uiState.test {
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
        val vm = ExpenseListViewModel(repo(InMemoryExpensesRepository.ListSeed.Empty))

        vm.uiState.test {
            assertEquals(ExpenseListResult.Loading, awaitItem().result)
            assertEquals(ExpenseListResult.Empty, awaitItem().result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init with error seed emits Loading then Error`() = runTest {
        val vm = ExpenseListViewModel(repo(InMemoryExpensesRepository.ListSeed.Error))

        vm.uiState.test {
            assertEquals(ExpenseListResult.Loading, awaitItem().result)
            assertEquals(ExpenseListResult.Error, awaitItem().result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `retry after error resolves to the new terminal`() = runTest {
        val backing = repo(InMemoryExpensesRepository.ListSeed.Error)
        val vm = ExpenseListViewModel(backing)

        vm.uiState.test {
            assertEquals(ExpenseListResult.Loading, awaitItem().result)
            assertEquals(ExpenseListResult.Error, awaitItem().result)

            backing.listSeed = InMemoryExpensesRepository.ListSeed.Default
            vm.onRetry()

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
        val vm = ExpenseListViewModel(repo(InMemoryExpensesRepository.ListSeed.Default))

        vm.events.test {
            vm.onExpenseTapped("exp_123")
            assertEquals(ExpenseListEvent.EditExpense("exp_123"), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onAddExpenseTapped emits AddExpense event`() = runTest {
        val vm = ExpenseListViewModel(repo(InMemoryExpensesRepository.ListSeed.Default))

        vm.events.test {
            vm.onAddExpenseTapped()
            assertEquals(ExpenseListEvent.AddExpense, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
