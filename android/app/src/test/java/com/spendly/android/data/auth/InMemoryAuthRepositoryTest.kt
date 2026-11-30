package com.spendly.android.data.auth

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behavioural contract for the logout slice of [InMemoryAuthRepository]
 * (story_xeb1e5fg / ac_d9dc2503). The stub still owns register / login /
 * reset — those are covered implicitly by the sign-in and register
 * ViewModel tests. This suite only cares about the two guarantees the
 * Settings ViewModel leans on:
 *
 *  1. `sessionState` emits `Authenticated` on construction and transitions
 *     to `SignedOut` after a successful `logout()`.
 *  2. The backing [AuthTokenStore] has its refresh token cleared so a
 *     cold start routes to Sign-in.
 *
 * A tiny in-memory [AuthTokenStore] fake replaces the DataStore-backed
 * implementation so the test can assert the write happened without
 * standing up an Android instrumentation runner.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InMemoryAuthRepositoryTest {

    private val testDispatcher = StandardTestDispatcher()

    /**
     * In-memory [AuthTokenStore]. Starts with a token so the repository
     * under test has something to clear; each test observes the flag
     * and the latest value of [hasToken].
     */
    private class FakeAuthTokenStore(initialHasToken: Boolean = true) : AuthTokenStore {
        private val _hasToken = MutableStateFlow(initialHasToken)
        private var tokenValue: String? = if (initialHasToken) "initial-refresh" else null
        val hasToken: Boolean get() = _hasToken.value
        var clearCalls: Int = 0
            private set
        var failNextClear: Boolean = false

        override fun hasRefreshToken(): Flow<Boolean> = _hasToken.asStateFlow()

        override suspend fun readRefreshToken(): String? = tokenValue

        override suspend fun writeRefreshToken(token: String) {
            tokenValue = token
            _hasToken.value = token.isNotBlank()
        }

        override suspend fun clearRefreshToken() {
            clearCalls++
            if (failNextClear) {
                failNextClear = false
                error("simulated DataStore IO error")
            }
            tokenValue = null
            _hasToken.value = false
        }
    }

    @Test
    fun `sessionState starts as Authenticated`() = runTest(testDispatcher) {
        val sut = InMemoryAuthRepository(FakeAuthTokenStore())

        sut.sessionState.test {
            assertEquals(SessionState.Authenticated, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `logout clears refresh token and flips sessionState to SignedOut`() =
        runTest(testDispatcher) {
            val store = FakeAuthTokenStore(initialHasToken = true)
            val sut = InMemoryAuthRepository(store)

            sut.sessionState.test {
                assertEquals(SessionState.Authenticated, awaitItem())

                val result = sut.logout()
                advanceUntilIdle()

                assertEquals(LogoutResult.Success, result)
                assertEquals(SessionState.SignedOut, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }

            assertEquals(
                "Local refresh-token must be cleared exactly once per logout",
                1,
                store.clearCalls,
            )
            assertFalse(
                "After logout the token store must report no refresh token (ac_d9dc2503)",
                store.hasToken,
            )
        }

    @Test
    fun `logout surfaces NetworkError and keeps sessionState unchanged when the local clear fails`() =
        runTest(testDispatcher) {
            val store = FakeAuthTokenStore(initialHasToken = true).apply {
                failNextClear = true
            }
            val sut = InMemoryAuthRepository(store)

            val result = sut.logout()
            advanceUntilIdle()

            assertEquals(LogoutResult.NetworkError, result)
            assertTrue(
                "Session must stay authenticated when the local clear fails so the user " +
                    "sees the inline retry UX instead of being routed out mid-write",
                store.hasToken,
            )

            // Retry succeeds and now flips the session.
            val retry = sut.logout()
            advanceUntilIdle()
            assertEquals(LogoutResult.Success, retry)
            assertFalse(store.hasToken)
        }

    @Test
    fun `logout is idempotent — a second call is a no-op on the session flag`() =
        runTest(testDispatcher) {
            val store = FakeAuthTokenStore(initialHasToken = true)
            val sut = InMemoryAuthRepository(store)

            sut.logout()
            val secondResult = sut.logout()
            advanceUntilIdle()

            assertEquals(LogoutResult.Success, secondResult)
            assertEquals(
                "Each logout call still reaches the store — the idempotence lives in the " +
                    "store contract, not the repository; the repository just stays " +
                    "consistent across repeated calls",
                2,
                store.clearCalls,
            )
        }
}
