package com.spendly.android.data.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Exercises the stub [InMemorySettingsRepository] so every design-spec
 * terminal (Loading / Data / Error) has a pinned test and the error
 * seed propagates on refresh. Mirrors `InMemoryExpensesRepositoryTest`
 * on dispatcher idioms.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InMemorySettingsRepositoryTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        // The repo kicks off its initial fetch from `init` against
        // Dispatchers.Main.immediate. Routing Main onto a test
        // dispatcher gives the test control over the simulated latency
        // via `advanceTimeBy` without racing a real background scope.
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `default seed shape matches design-spec fixture`() {
        val fixture = InMemorySettingsRepository.DEFAULT_PREFERENCES
        assertEquals("demo@spendly.app", fixture.email)
        assertEquals("USD", fixture.currencyCode)
        assertEquals("1.0.0", fixture.appVersion)
    }

    @Test
    fun `initial state is Loading before latency elapses`() = runTest(testDispatcher) {
        val repo = InMemorySettingsRepository()
        // Drain any immediate coroutine scheduling without advancing time.
        runCurrent()
        assertEquals(SettingsResult.Loading, repo.preferences.value)
    }

    @Test
    fun `init transitions Loading to Data after the simulated latency`() =
        runTest(testDispatcher) {
            val repo = InMemorySettingsRepository()
            runCurrent()
            assertEquals(SettingsResult.Loading, repo.preferences.value)

            advanceTimeBy(InMemorySettingsRepository.SIMULATED_LATENCY_MS + 1)
            runCurrent()

            val terminal = repo.preferences.value
            assertTrue(
                "Expected SettingsResult.Data after init fetch, got $terminal",
                terminal is SettingsResult.Data,
            )
            val data = (terminal as SettingsResult.Data).preferences
            assertEquals(InMemorySettingsRepository.DEFAULT_PREFERENCES, data)
        }

    @Test
    fun `error seed propagates through refresh with the configured reason`() =
        runTest(testDispatcher) {
            val repo = InMemorySettingsRepository()
            advanceUntilIdle()
            assertNotNull(repo.preferences.value)

            repo.errorSeed = SettingsResult.ErrorReason.Network
            // Launch refresh in the test scope so `advanceTimeBy` controls it.
            val refreshJob = launch { repo.refresh() }
            runCurrent()
            assertEquals(SettingsResult.Loading, repo.preferences.value)

            advanceTimeBy(InMemorySettingsRepository.SIMULATED_LATENCY_MS + 1)
            runCurrent()
            refreshJob.join()

            val terminal = repo.preferences.value
            assertTrue(
                "Expected SettingsResult.Error after error seed, got $terminal",
                terminal is SettingsResult.Error,
            )
            assertEquals(
                SettingsResult.ErrorReason.Network,
                (terminal as SettingsResult.Error).reason,
            )
        }

    @Test
    fun `refresh after error seed cleared returns to Data`() = runTest(testDispatcher) {
        val repo = InMemorySettingsRepository()
        advanceUntilIdle()

        // Error terminal, then clear the seed and refresh again.
        repo.errorSeed = SettingsResult.ErrorReason.Server
        launch { repo.refresh() }
        advanceUntilIdle()
        assertTrue(repo.preferences.value is SettingsResult.Error)

        repo.errorSeed = null
        launch { repo.refresh() }
        advanceUntilIdle()

        val terminal = repo.preferences.value
        assertTrue(
            "Expected SettingsResult.Data after clearing error seed, got $terminal",
            terminal is SettingsResult.Data,
        )
    }

    @Test
    fun `setCurrency Success updates preferences StateFlow with the new code`() =
        runTest(testDispatcher) {
            val repo = InMemorySettingsRepository()
            advanceUntilIdle()
            val before = (repo.preferences.value as SettingsResult.Data).preferences
            assertEquals("USD", before.currencyCode)

            val resultJob = async { repo.setCurrency("EUR") }
            advanceUntilIdle()

            assertEquals(SetCurrencyResult.Success, resultJob.await())
            val after = (repo.preferences.value as SettingsResult.Data).preferences
            assertEquals("EUR", after.currencyCode)
            // Other fields must survive the write
            assertEquals(before.email, after.email)
            assertEquals(before.appVersion, after.appVersion)
        }

    @Test
    fun `setCurrency NetworkError leaves preferences unchanged`() = runTest(testDispatcher) {
        val repo = InMemorySettingsRepository()
        advanceUntilIdle()
        val before = (repo.preferences.value as SettingsResult.Data).preferences

        repo.setCurrencyErrorSeed = SetCurrencyResult.NetworkError
        val resultJob = async { repo.setCurrency("EUR") }
        advanceUntilIdle()

        assertEquals(SetCurrencyResult.NetworkError, resultJob.await())
        val after = (repo.preferences.value as SettingsResult.Data).preferences
        assertEquals(
            "Preferences must not change on a NetworkError write",
            before,
            after,
        )
    }

    @Test
    fun `setCurrency ServerError leaves preferences unchanged`() = runTest(testDispatcher) {
        val repo = InMemorySettingsRepository()
        advanceUntilIdle()
        val before = (repo.preferences.value as SettingsResult.Data).preferences

        repo.setCurrencyErrorSeed = SetCurrencyResult.ServerError
        val resultJob = async { repo.setCurrency("EUR") }
        advanceUntilIdle()

        assertEquals(SetCurrencyResult.ServerError, resultJob.await())
        val after = (repo.preferences.value as SettingsResult.Data).preferences
        assertEquals(before, after)
    }
}
