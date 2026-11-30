package com.spendly.android.ui.splash

import app.cash.turbine.test
import com.spendly.android.data.auth.AuthTokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SplashViewModelTest {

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
    fun `emits SignIn when no refresh token is stored`() = runTest {
        val vm = SplashViewModel(fakeStore(hasToken = false))

        vm.destination.test {
            // Initial Pending emission is replaced by SignIn once the Flow drains.
            assertEquals(SplashDestination.Pending, awaitItem())
            assertEquals(SplashDestination.SignIn, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `emits Dashboard when refresh token is stored`() = runTest {
        val vm = SplashViewModel(fakeStore(hasToken = true))

        vm.destination.test {
            assertEquals(SplashDestination.Pending, awaitItem())
            assertEquals(SplashDestination.Dashboard, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `falls back to SignIn when the token source throws`() = runTest {
        val throwingStore = object : AuthTokenStore {
            override fun hasRefreshToken() = flow<Boolean> {
                throw IllegalStateException("datastore down")
            }
            override suspend fun readRefreshToken(): String? = null
            override suspend fun writeRefreshToken(token: String) = Unit
            override suspend fun clearRefreshToken() = Unit
        }

        val vm = SplashViewModel(throwingStore)

        vm.destination.test {
            assertEquals(SplashDestination.Pending, awaitItem())
            assertEquals(SplashDestination.SignIn, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun fakeStore(hasToken: Boolean): AuthTokenStore =
        object : AuthTokenStore {
            override fun hasRefreshToken() = flowOf(hasToken)
            override suspend fun readRefreshToken(): String? =
                if (hasToken) "refresh-token" else null
            override suspend fun writeRefreshToken(token: String) = Unit
            override suspend fun clearRefreshToken() = Unit
        }
}
