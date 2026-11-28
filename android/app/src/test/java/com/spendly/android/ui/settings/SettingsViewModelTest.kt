package com.spendly.android.ui.settings

import app.cash.turbine.test
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.LoginResult
import com.spendly.android.data.auth.LogoutResult
import com.spendly.android.data.auth.PasswordResetResult
import com.spendly.android.data.auth.RegisterResult
import com.spendly.android.data.auth.SessionState
import com.spendly.android.data.settings.InMemorySettingsRepository
import com.spendly.android.data.settings.SetCurrencyResult
import com.spendly.android.data.settings.SettingsRepository
import com.spendly.android.data.settings.SettingsResult
import com.spendly.android.data.settings.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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
 *   - Sign-out tap opens the dialog + does not run the logout call
 *   - Cancel closes the dialog without a write
 *   - Confirm clears the session and emits NavigateToSignIn
 *   - Logout network error keeps the dialog open with an inline error
 *   - Second confirm while a logout is in flight is dropped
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

    /**
     * Fake [AuthRepository] that lets each test decide the outcome of a
     * logout call + exposes a counter of invocations. Only the logout
     * surface is exercised here; the other methods throw so a test that
     * accidentally calls into them fails loud instead of silently
     * returning a stub value.
     */
    private class FakeAuthRepository(
        private val logoutResult: LogoutResult = LogoutResult.Success,
    ) : AuthRepository {
        private val _session =
            MutableStateFlow<SessionState>(SessionState.Authenticated)
        override val sessionState: Flow<SessionState> = _session.asStateFlow()

        var logoutCalls: Int = 0
            private set

        override suspend fun register(
            email: String,
            password: String,
            currencyCode: String,
        ): RegisterResult = error("register not used in SettingsViewModelTest")

        override suspend fun login(email: String, password: String): LoginResult =
            error("login not used in SettingsViewModelTest")

        override suspend fun requestPasswordReset(email: String): PasswordResetResult =
            error("requestPasswordReset not used in SettingsViewModelTest")

        override suspend fun logout(): LogoutResult {
            logoutCalls++
            if (logoutResult is LogoutResult.Success) {
                _session.value = SessionState.SignedOut
            }
            return logoutResult
        }
    }

    private fun vm(
        repo: SettingsRepository = FakeSettingsRepository(),
        auth: AuthRepository = FakeAuthRepository(),
    ): SettingsViewModel =
        SettingsViewModel(settingsRepository = repo, authRepository = auth)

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
    fun `tapping logout opens confirm dialog and does not clear session yet`() =
        runTest(testDispatcher) {
            // ac_1ad292d2 split-brain: the tap must open the confirmation,
            // NOT immediately clear the session. A one-tap destructive
            // action is the bug this test guards against.
            val auth = FakeAuthRepository()
            val sut = vm(auth = auth)
            runCurrent()

            sut.events.test {
                sut.onSignOutTapped()
                expectNoEvents()
            }
            assertTrue(
                "Confirm dialog must open on the first tap",
                sut.state.value.signOutDialogOpen,
            )
            assertFalse(
                "Dialog opens in resting state — no in-flight call yet",
                sut.state.value.signOutInProgress,
            )
            assertEquals(
                "Logout must not run until the destructive button is confirmed",
                0,
                auth.logoutCalls,
            )
        }

    @Test
    fun `cancelling logout dismisses dialog without a write`() = runTest(testDispatcher) {
        val auth = FakeAuthRepository()
        val sut = vm(auth = auth)
        runCurrent()
        sut.onSignOutTapped()
        assertTrue(sut.state.value.signOutDialogOpen)

        sut.events.test {
            sut.onDismissSignOut()
            expectNoEvents()
        }
        assertFalse(sut.state.value.signOutDialogOpen)
        assertEquals(
            "Cancel must never reach the repository",
            0,
            auth.logoutCalls,
        )
    }

    @Test
    fun `confirming logout clears session and emits NavigateToSignIn`() =
        runTest(testDispatcher) {
            // ac_d9dc2503: session cleared. ac_d5d6482f: host routes to
            // Sign-in. Turbine is used to assert the exact event — the
            // SharedFlow replays nothing, so an `expectNoEvents` before
            // the emission would false-positive; we only assert the
            // awaitItem().
            val auth = FakeAuthRepository(logoutResult = LogoutResult.Success)
            val sut = vm(auth = auth)
            runCurrent()
            sut.onSignOutTapped()
            assertTrue(sut.state.value.signOutDialogOpen)

            sut.events.test {
                sut.onConfirmSignOut()
                advanceUntilIdle()
                assertEquals(SettingsEvent.NavigateToSignIn, awaitItem())
            }

            assertEquals(1, auth.logoutCalls)
            val state = sut.state.value
            assertFalse(
                "Dialog must close once the session has been cleared",
                state.signOutDialogOpen,
            )
            assertFalse(state.signOutInProgress)
            assertFalse(state.signOutErrorVisible)
        }

    @Test
    fun `logout network error leaves dialog open with error line and allows retry`() =
        runTest(testDispatcher) {
            val auth = FakeAuthRepository(logoutResult = LogoutResult.NetworkError)
            val sut = vm(auth = auth)
            runCurrent()
            sut.onSignOutTapped()

            sut.events.test {
                sut.onConfirmSignOut()
                advanceUntilIdle()
                expectNoEvents()
            }

            val state = sut.state.value
            assertTrue(
                "Dialog must stay open so the user can retry",
                state.signOutDialogOpen,
            )
            assertTrue(
                "Error line must be visible after a failed attempt",
                state.signOutErrorVisible,
            )
            assertFalse(
                "In-flight flag must clear once the result comes back",
                state.signOutInProgress,
            )
            assertEquals(1, auth.logoutCalls)
        }

    @Test
    fun `second confirm while a logout is in flight is ignored`() = runTest(testDispatcher) {
        val auth = FakeAuthRepository(logoutResult = LogoutResult.Success)
        val sut = vm(auth = auth)
        runCurrent()
        sut.onSignOutTapped()

        // Fire twice without pumping the dispatcher between calls — the
        // VM must short-circuit the second call via the in-flight guard.
        sut.onConfirmSignOut()
        sut.onConfirmSignOut()
        advanceUntilIdle()

        assertEquals(
            "In-flight guard must drop the second confirm",
            1,
            auth.logoutCalls,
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
