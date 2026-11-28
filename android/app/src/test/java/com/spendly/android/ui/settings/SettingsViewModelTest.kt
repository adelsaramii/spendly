package com.spendly.android.ui.settings

import app.cash.turbine.test
import com.spendly.android.data.settings.InMemorySettingsRepository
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Covers every state transition + one-shot event the Settings screen
 * depends on:
 *   - initial Loading frame
 *   - Loading -> Data projection with hydrated rows
 *   - Loading -> Error projection with "—" placeholder rows
 *   - Sign-out tap opens the dialog
 *   - Dismiss closes the dialog without firing an event
 *   - Confirm fires SignOutRequested + closes the dialog
 *   - Rows dispatch the correct one-shot nav events
 *
 * A fake [SettingsRepository] is used instead of the in-memory stub so
 * the test controls emissions directly without plumbing `advanceTimeBy`
 * into every case — that's covered by
 * `InMemorySettingsRepositoryTest`. Separation keeps each test focused
 * on ViewModel semantics.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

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
     * Deterministic in-memory repository used by every test. Its backing
     * StateFlow starts on `Loading` and can be flipped by `emit` so
     * each test walks through the exact transitions it cares about.
     */
    private class FakeSettingsRepository : SettingsRepository {
        private val _state = MutableStateFlow<SettingsResult>(SettingsResult.Loading)
        override val preferences: StateFlow<SettingsResult> = _state.asStateFlow()
        override suspend fun refresh() { /* test driver pushes emissions directly */ }
        override suspend fun setCurrency(code: String): SetCurrencyResult =
            SetCurrencyResult.Success
        fun emit(result: SettingsResult) { _state.update { result } }
    }

    private fun vm(repo: SettingsRepository = FakeSettingsRepository()): SettingsViewModel =
        SettingsViewModel(settingsRepository = repo)

    @Test
    fun `initial state is Loading with default rows and no dialog`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        val state = sut.state.value
        assertEquals(SettingsMode.Loading, state.mode)
        assertNull("Loading leaves user unresolved", state.user)
        assertEquals(SettingsUiState.DEFAULT_ROWS, state.rows)
        assertFalse("Dialog must start closed", state.signOutDialogOpen)
    }

    @Test
    fun `Data emission hydrates user header and row trailing values`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()
        val sut = vm(repo)
        runCurrent()

        repo.emit(
            SettingsResult.Data(
                UserPreferences(
                    email = "demo@spendly.app",
                    currencyCode = "USD",
                    appVersion = "1.0.0",
                ),
            ),
        )
        advanceUntilIdle()

        val state = sut.state.value
        assertEquals(SettingsMode.Data, state.mode)
        assertNotNull(state.user)
        assertEquals("demo@spendly.app", state.user?.email)
        assertEquals("DE", state.user?.initials)

        val currencyRow = state.rows.first { it.kind == SettingsRowKind.Currency }
        assertEquals("USD", currencyRow.trailingValue)

        val categoriesRow = state.rows.first { it.kind == SettingsRowKind.Categories }
        assertNull("Categories uses chevron, not trailing value", categoriesRow.trailingValue)

        val aboutRow = state.rows.first { it.kind == SettingsRowKind.About }
        assertEquals("1.0.0", aboutRow.trailingValue)
    }

    @Test
    fun `Error emission projects placeholder rows and no user header`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()
        val sut = vm(repo)
        runCurrent()

        repo.emit(SettingsResult.Error(SettingsResult.ErrorReason.Network))
        advanceUntilIdle()

        val state = sut.state.value
        assertEquals(SettingsMode.Error, state.mode)
        assertNull(state.user)
        assertEquals("—", state.rows.first { it.kind == SettingsRowKind.Currency }.trailingValue)
        assertNull(state.rows.first { it.kind == SettingsRowKind.Categories }.trailingValue)
        assertEquals("—", state.rows.first { it.kind == SettingsRowKind.About }.trailingValue)
    }

    @Test
    fun `onSignOutTapped opens the confirm dialog without emitting`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.events.test {
            sut.onSignOutTapped()
            expectNoEvents()
        }
        assertTrue(sut.state.value.signOutDialogOpen)
    }

    @Test
    fun `onDismissSignOut closes the dialog without emitting`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()
        sut.onSignOutTapped()
        assertTrue(sut.state.value.signOutDialogOpen)

        sut.events.test {
            sut.onDismissSignOut()
            expectNoEvents()
        }
        assertFalse(sut.state.value.signOutDialogOpen)
    }

    @Test
    fun `onConfirmSignOut emits SignOutRequested and closes the dialog`() =
        runTest(testDispatcher) {
            val sut = vm()
            runCurrent()
            sut.onSignOutTapped()
            assertTrue(sut.state.value.signOutDialogOpen)

            sut.events.test {
                sut.onConfirmSignOut()
                assertEquals(SettingsEvent.SignOutRequested, awaitItem())
            }
            assertFalse(
                "Dialog must close before the host handles the event",
                sut.state.value.signOutDialogOpen,
            )
        }

    @Test
    fun `onCurrencyTapped emits NavigateToCurrencyPicker`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.events.test {
            sut.onCurrencyTapped()
            assertEquals(SettingsEvent.NavigateToCurrencyPicker, awaitItem())
        }
    }

    @Test
    fun `onCategoriesTapped emits NavigateToCategories`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.events.test {
            sut.onCategoriesTapped()
            assertEquals(SettingsEvent.NavigateToCategories, awaitItem())
        }
    }

    @Test
    fun `onAboutTapped emits NavigateToAbout`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.events.test {
            sut.onAboutTapped()
            assertEquals(SettingsEvent.NavigateToAbout, awaitItem())
        }
    }

    @Test
    fun `initialsFor handles emails without separators by taking first two letters`() {
        assertEquals("DE", SettingsViewModel.initialsFor("demo@spendly.app"))
        assertEquals("AB", SettingsViewModel.initialsFor("abc@spendly.app"))
    }

    @Test
    fun `initialsFor splits dotted or dashed local parts`() {
        assertEquals("JD", SettingsViewModel.initialsFor("jane.doe@spendly.app"))
        assertEquals("JD", SettingsViewModel.initialsFor("jane_doe@spendly.app"))
        assertEquals("JD", SettingsViewModel.initialsFor("jane-doe@spendly.app"))
    }

    @Test
    fun `initialsFor falls back to question mark on empty input`() {
        assertEquals("?", SettingsViewModel.initialsFor(""))
        assertEquals("?", SettingsViewModel.initialsFor("   "))
    }

    /**
     * End-to-end sanity check: when the real stub repository is wired in,
     * the ViewModel observes Loading first and then Data after the
     * simulated latency elapses. Leans on `advanceUntilIdle` to drain
     * the repo's `init` fetch coroutine.
     */
    @Test
    fun `stub repository walks ViewModel from Loading to Data`() = runTest(testDispatcher) {
        val repo = InMemorySettingsRepository()
        val sut = vm(repo)
        runCurrent()
        assertEquals(SettingsMode.Loading, sut.state.value.mode)

        advanceUntilIdle()
        assertEquals(SettingsMode.Data, sut.state.value.mode)
        assertEquals("USD", sut.state.value.rows.first { it.kind == SettingsRowKind.Currency }.trailingValue)
    }
}
