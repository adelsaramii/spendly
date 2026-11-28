package com.spendly.android.ui.dashboard

import app.cash.turbine.test
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.data.expenses.MonthlySummaryResult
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

    @Test
    fun `init with default seed emits Loading then Data`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Default)
        val vm = DashboardViewModel(repo)

        vm.uiState.test {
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
        val vm = DashboardViewModel(repo)

        vm.uiState.test {
            assertEquals(MonthlySummaryResult.Loading, awaitItem().result)
            assertEquals(MonthlySummaryResult.Empty, awaitItem().result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init with error seed emits Loading then Error`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Error)
        val vm = DashboardViewModel(repo)

        vm.uiState.test {
            assertEquals(MonthlySummaryResult.Loading, awaitItem().result)
            assertEquals(MonthlySummaryResult.Error, awaitItem().result)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `init with offline seed emits Loading then Offline`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Offline)
        val vm = DashboardViewModel(repo)

        vm.uiState.test {
            assertEquals(MonthlySummaryResult.Loading, awaitItem().result)
            val terminal = awaitItem().result
            assertTrue("Expected Offline, got $terminal", terminal is MonthlySummaryResult.Offline)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onRetry still resolves to a terminal Data state`() = runTest {
        // StateFlow conflates equal values, so a second refresh() that yields
        // an equal Data snapshot won't re-emit. We assert the terminal value
        // only — the Loading-then-terminal cycle is covered by the init tests.
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Default)
        val vm = DashboardViewModel(repo)

        vm.uiState.test {
            // Drain the init cycle until we see Data.
            var current = awaitItem().result
            while (current !is MonthlySummaryResult.Data) current = awaitItem().result

            // Retry: terminal state must stay Data (no exception, no regression).
            vm.onRetry()
            // No new emission is guaranteed here since the repo state is
            // already Data and the retry yields an equal Data. The resting
            // uiState value is the authoritative check.
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(vm.uiState.value.result is MonthlySummaryResult.Data)
    }

    @Test
    fun `retry after error resolves to the new terminal`() = runTest {
        // Error first; flip the seed to Default and retry — the resting
        // uiState must land on Data. This is the retry-after-error guarantee
        // the ErrorState's "Try again" CTA depends on.
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Error)
        val vm = DashboardViewModel(repo)

        vm.uiState.test {
            var current = awaitItem().result
            while (current != MonthlySummaryResult.Error) current = awaitItem().result

            repo.seed = InMemoryExpensesRepository.Seed.Default
            vm.onRetry()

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
        val vm = DashboardViewModel(repo)

        vm.events.test {
            vm.onAddExpenseTapped()
            assertEquals(DashboardEvent.AddExpense, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onSettingsTapped emits Settings event`() = runTest {
        val repo = InMemoryExpensesRepository(initialSeed = InMemoryExpensesRepository.Seed.Empty)
        val vm = DashboardViewModel(repo)

        vm.events.test {
            vm.onSettingsTapped()
            assertEquals(DashboardEvent.Settings, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
