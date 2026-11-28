package com.spendly.android.ui.fab

import app.cash.turbine.test
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.data.settings.SetCurrencyResult
import com.spendly.android.data.settings.SettingsRepository
import com.spendly.android.data.settings.SettingsResult
import com.spendly.android.data.settings.UserPreferences
import com.spendly.android.ui.dashboard.DashboardEvent
import com.spendly.android.ui.dashboard.DashboardViewModel
import com.spendly.android.ui.expenses.ExpenseListEvent
import com.spendly.android.ui.expenses.ExpenseListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Story: `story_qpqqn1dd` — Quick-Add Expense FAB.
 * Pins AC `ac_7134e2ae`: "Tapping FAB navigates to Add Expense screen."
 *
 * This test proves the FAB wiring end-to-end at the composable's ViewModel
 * seam: the stateless `DashboardScreenContent` / `ExpenseListScreenContent`
 * route their FAB `onClick` into the stateful screen's `viewModel::onAddExpenseTapped`,
 * which emits an `AddExpense` event on the VM's events SharedFlow, which the
 * stateful screen's `LaunchedEffect(Unit) { ... }` collects and forwards to
 * the outer `onAddExpenseTapped` callback the NavGraph passes
 * (`navController.navigate(ADD_EXPENSE)`).
 *
 * The seam we can deterministically test in JVM is VM → event. The downstream
 * NavController dispatch is proven by the live-emulator screenshots under
 * `docs/evidence/pr-54-quick-add-fab/` and by the Paparazzi snapshots that
 * render the FAB on both screens.
 *
 * Why this file exists separately from the per-VM test files: this is the
 * AC-level pin — if someone later deletes the `onAddExpenseTapped()` hook or
 * swaps the event type, this test fails with a message that names the story
 * + AC, which keeps the traceability loud and unmissable.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QuickAddFabWiringTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val _state = MutableStateFlow<SettingsResult>(
            SettingsResult.Data(
                UserPreferences(
                    email = "demo@spendly.app",
                    currencyCode = "USD",
                    appVersion = "1.0.0",
                ),
            ),
        )
        override val preferences: StateFlow<SettingsResult> = _state.asStateFlow()
        override suspend fun refresh() { /* unused */ }
        override suspend fun setCurrency(code: String): SetCurrencyResult =
            SetCurrencyResult.Success
    }

    /**
     * AC `ac_7134e2ae`, Dashboard surface: the FAB on scr_dashbrd1 emits a
     * `DashboardEvent.AddExpense`. The stateful screen's `LaunchedEffect`
     * handler maps that to `navController.navigate(ADD_EXPENSE)`.
     */
    @Test
    fun `ac_7134e2ae dashboard FAB tap emits AddExpense event`() = runTest {
        val vm = DashboardViewModel(
            expensesRepository = InMemoryExpensesRepository(
                initialSeed = InMemoryExpensesRepository.Seed.Default,
            ),
            settingsRepository = FakeSettingsRepository(),
        )

        vm.events.test {
            vm.onAddExpenseTapped()
            assertEquals(
                "Dashboard FAB must emit AddExpense per ac_7134e2ae",
                DashboardEvent.AddExpense,
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * AC `ac_7134e2ae`, Expense List surface: scr_explist1's FAB mirrors
     * the Dashboard's — emits an `ExpenseListEvent.AddExpense` the stateful
     * screen routes to the same `ADD_EXPENSE` destination.
     */
    @Test
    fun `ac_7134e2ae expense list FAB tap emits AddExpense event`() = runTest {
        val vm = ExpenseListViewModel(
            expensesRepository = InMemoryExpensesRepository(
                initialListSeed = InMemoryExpensesRepository.ListSeed.Default,
            ),
            settingsRepository = FakeSettingsRepository(),
        )

        vm.events.test {
            vm.onAddExpenseTapped()
            assertEquals(
                "Expense List FAB must emit AddExpense per ac_7134e2ae",
                ExpenseListEvent.AddExpense,
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * Guards against a regression where the VM's `AddExpense` event is
     * single-fire-and-drop: two quick taps on the FAB — e.g. a user
     * double-tapping — must both land as emissions. The
     * `MutableSharedFlow(extraBufferCapacity = 1)` seam the VMs use is
     * lossy if the collector is slow, so we assert the hot-stream shape
     * when drained synchronously here (not the real race, but a
     * contract-level pin).
     */
    @Test
    fun `ac_7134e2ae dashboard FAB double-tap emits AddExpense twice`() = runTest {
        val vm = DashboardViewModel(
            expensesRepository = InMemoryExpensesRepository(
                initialSeed = InMemoryExpensesRepository.Seed.Default,
            ),
            settingsRepository = FakeSettingsRepository(),
        )

        vm.events.test {
            vm.onAddExpenseTapped()
            assertEquals(DashboardEvent.AddExpense, awaitItem())
            vm.onAddExpenseTapped()
            assertEquals(DashboardEvent.AddExpense, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
