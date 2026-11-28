package com.spendly.android.ui.settings.currency

import app.cash.turbine.test
import com.spendly.android.data.currency.Currency
import com.spendly.android.data.currency.CurrencyRepository
import com.spendly.android.data.currency.InMemoryCurrencyRepository
import com.spendly.android.data.settings.SetCurrencyResult
import com.spendly.android.data.settings.SettingsRepository
import com.spendly.android.data.settings.SettingsResult
import com.spendly.android.data.settings.UserPreferences
import kotlinx.coroutines.CompletableDeferred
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
 * Covers every state transition + one-shot event the Currency picker
 * ViewModel exposes. The error-rollback path is hard to snapshot (the
 * toast is transient) so it's pinned here rather than in Paparazzi.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CurrencyPickerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Trivial [CurrencyRepository] that returns a fixed list. */
    private class FakeCurrencyRepository(
        private val currencies: List<Currency> = InMemoryCurrencyRepository.CURRENCIES,
    ) : CurrencyRepository {
        override fun supportedCurrencies(): List<Currency> = currencies
    }

    /**
     * Fake [SettingsRepository] with a controllable preferences flow and
     * a configurable `setCurrency` outcome. Keeps tests focused on the
     * picker VM — repository-level timing is covered by its own tests.
     */
    private class FakeSettingsRepository(
        initial: SettingsResult = SettingsResult.Loading,
    ) : SettingsRepository {
        private val _state = MutableStateFlow(initial)
        override val preferences: StateFlow<SettingsResult> = _state.asStateFlow()
        override suspend fun refresh() { /* unused */ }

        /** Outcome for the next [setCurrency] call. */
        var nextResult: SetCurrencyResult = SetCurrencyResult.Success

        /**
         * If non-null, [setCurrency] awaits this deferred before
         * returning — lets the test observe the optimistic frame.
         */
        var inFlight: CompletableDeferred<Unit>? = null

        override suspend fun setCurrency(code: String): SetCurrencyResult {
            inFlight?.await()
            val outcome = nextResult
            if (outcome == SetCurrencyResult.Success) {
                _state.update { prev ->
                    when (prev) {
                        is SettingsResult.Data ->
                            SettingsResult.Data(prev.preferences.copy(currencyCode = code))
                        else -> prev
                    }
                }
            }
            return outcome
        }

        fun emit(result: SettingsResult) {
            _state.update { result }
        }
    }

    private fun vm(
        currency: CurrencyRepository = FakeCurrencyRepository(),
        settings: SettingsRepository = FakeSettingsRepository(),
    ): CurrencyPickerViewModel =
        CurrencyPickerViewModel(currencyRepository = currency, settingsRepository = settings)

    @Test
    fun `initial state is Loading with the full catalog and no selection`() =
        runTest(testDispatcher) {
            val sut = vm()
            runCurrent()

            val state = sut.state.value
            assertEquals(CurrencyPickerMode.Loading, state.mode)
            assertEquals(InMemoryCurrencyRepository.CURRENCIES, state.allCurrencies)
            assertEquals(
                "Filtered list must mirror all currencies when query is empty",
                state.allCurrencies,
                state.filteredCurrencies,
            )
            assertNull(state.selectedCode)
            assertNull(state.errorToast)
        }

    @Test
    fun `Data emission hydrates selectedCode from preferences`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository()
        val sut = vm(settings = repo)
        runCurrent()

        repo.emit(SettingsResult.Data(prefs("EUR")))
        advanceUntilIdle()

        val state = sut.state.value
        assertEquals(CurrencyPickerMode.Data, state.mode)
        assertEquals("EUR", state.selectedCode)
    }

    @Test
    fun `query filters by code case-insensitively`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.onQueryChange("usd")
        assertTrue(sut.state.value.filteredCurrencies.any { it.code == "USD" })
        assertTrue(sut.state.value.filteredCurrencies.none { it.code == "EUR" })
    }

    @Test
    fun `query filters by name case-insensitively`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.onQueryChange("euro")
        assertTrue(
            "EUR must be present on a name match for 'euro'",
            sut.state.value.filteredCurrencies.any { it.code == "EUR" },
        )
    }

    @Test
    fun `query with no match leaves filteredCurrencies empty`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.onQueryChange("zzzzz")
        assertTrue(sut.state.value.filteredCurrencies.isEmpty())
        // allCurrencies must survive so a cleared query restores the list.
        assertTrue(sut.state.value.allCurrencies.isNotEmpty())
    }

    @Test
    fun `clearing query restores the full list`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.onQueryChange("eur")
        sut.onQueryChange("")
        assertEquals(
            sut.state.value.allCurrencies,
            sut.state.value.filteredCurrencies,
        )
    }

    @Test
    fun `tap commits optimistically before the write resolves`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository(initial = SettingsResult.Data(prefs("USD")))
        val gate = CompletableDeferred<Unit>()
        repo.inFlight = gate
        val sut = vm(settings = repo)
        advanceUntilIdle()
        assertEquals("USD", sut.state.value.selectedCode)

        sut.onCurrencyTap("EUR")
        runCurrent()

        // Pre-resolution: UI already shows EUR, previous recorded as USD
        assertEquals("EUR", sut.state.value.selectedCode)
        assertEquals("EUR", sut.state.value.pendingCode)
        assertEquals("USD", sut.state.value.previousSelected)

        gate.complete(Unit)
    }

    @Test
    fun `successful commit emits NavigateBack and clears pending`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository(initial = SettingsResult.Data(prefs("USD")))
        val sut = vm(settings = repo)
        advanceUntilIdle()

        sut.events.test {
            sut.onCurrencyTap("EUR")
            assertEquals(CurrencyPickerEvent.NavigateBack, awaitItem())
        }
        advanceUntilIdle()

        val state = sut.state.value
        assertEquals("EUR", state.selectedCode)
        assertNull(state.pendingCode)
        assertNull(state.errorToast)
    }

    @Test
    fun `failed commit rolls back and sets errorToast`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository(initial = SettingsResult.Data(prefs("USD")))
        repo.nextResult = SetCurrencyResult.NetworkError
        val sut = vm(settings = repo)
        advanceUntilIdle()

        sut.events.test {
            sut.onCurrencyTap("EUR")
            expectNoEvents()
            advanceUntilIdle()
            expectNoEvents()
        }

        val state = sut.state.value
        assertEquals(
            "Row must snap back to the previous selection on error",
            "USD",
            state.selectedCode,
        )
        assertNull(state.pendingCode)
        assertNull(
            "previousSelected must be cleared on error rollback, matching the Success branch",
            state.previousSelected,
        )
        assertEquals(CurrencyErrorToast.SaveFailed, state.errorToast)
    }

    @Test
    fun `server error also rolls back`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository(initial = SettingsResult.Data(prefs("USD")))
        repo.nextResult = SetCurrencyResult.ServerError
        val sut = vm(settings = repo)
        advanceUntilIdle()

        sut.onCurrencyTap("EUR")
        advanceUntilIdle()

        val state = sut.state.value
        assertEquals("USD", state.selectedCode)
        assertNull(state.previousSelected)
        assertEquals(CurrencyErrorToast.SaveFailed, state.errorToast)
    }

    @Test
    fun `onErrorConsumed clears the toast`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository(initial = SettingsResult.Data(prefs("USD")))
        repo.nextResult = SetCurrencyResult.NetworkError
        val sut = vm(settings = repo)
        advanceUntilIdle()

        sut.onCurrencyTap("EUR")
        advanceUntilIdle()
        assertNotNull(sut.state.value.errorToast)

        sut.onErrorConsumed()
        assertNull(sut.state.value.errorToast)
    }

    @Test
    fun `tapping the already-selected currency still fires NavigateBack without a write`() =
        runTest(testDispatcher) {
            val repo = FakeSettingsRepository(initial = SettingsResult.Data(prefs("USD")))
            repo.nextResult = SetCurrencyResult.NetworkError // would fail if invoked
            val sut = vm(settings = repo)
            advanceUntilIdle()

            sut.events.test {
                sut.onCurrencyTap("USD")
                assertEquals(CurrencyPickerEvent.NavigateBack, awaitItem())
            }
            // Selection untouched; no error toast.
            assertEquals("USD", sut.state.value.selectedCode)
            assertNull(sut.state.value.errorToast)
        }

    @Test
    fun `onBack fires NavigateBack`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.events.test {
            sut.onBack()
            assertEquals(CurrencyPickerEvent.NavigateBack, awaitItem())
        }
    }

    @Test
    fun `tap during an in-flight write is ignored`() = runTest(testDispatcher) {
        val repo = FakeSettingsRepository(initial = SettingsResult.Data(prefs("USD")))
        val gate = CompletableDeferred<Unit>()
        repo.inFlight = gate
        val sut = vm(settings = repo)
        advanceUntilIdle()

        sut.onCurrencyTap("EUR")
        runCurrent()
        assertEquals("EUR", sut.state.value.pendingCode)

        // Second tap while pending should not replace the pending code.
        sut.onCurrencyTap("GBP")
        runCurrent()
        assertEquals(
            "In-flight write must block subsequent taps",
            "EUR",
            sut.state.value.pendingCode,
        )

        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `preferences emission mid-flight does not clobber optimistic selection`() =
        runTest(testDispatcher) {
            val repo = FakeSettingsRepository(initial = SettingsResult.Data(prefs("USD")))
            val gate = CompletableDeferred<Unit>()
            repo.inFlight = gate
            val sut = vm(settings = repo)
            advanceUntilIdle()

            sut.onCurrencyTap("EUR")
            runCurrent()
            assertEquals("EUR", sut.state.value.selectedCode)

            // A fresh Data emission (e.g. a parallel refresh) should
            // not override the optimistic row.
            repo.emit(SettingsResult.Data(prefs("USD")))
            runCurrent()
            assertEquals("EUR", sut.state.value.selectedCode)

            gate.complete(Unit)
            advanceUntilIdle()
        }

    @Test
    fun `filterCurrencies helper covers code and name matches`() {
        val all = InMemoryCurrencyRepository.CURRENCIES
        assertTrue(filterCurrencies(all, "usd").any { it.code == "USD" })
        assertTrue(filterCurrencies(all, "pound").any { it.code == "GBP" })
        assertFalse(filterCurrencies(all, "xxxxx").any { it.code == "USD" })
        assertEquals(all, filterCurrencies(all, "  "))
    }

    private fun prefs(code: String): UserPreferences = UserPreferences(
        email = "demo@spendly.app",
        currencyCode = code,
        appVersion = "1.0.0",
    )
}
