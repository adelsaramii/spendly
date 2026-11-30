package com.spendly.android.ui.navigation

import app.cash.turbine.test
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.AuthState
import com.spendly.android.data.auth.AuthUser
import com.spendly.android.data.auth.LoginResult
import com.spendly.android.data.auth.LogoutResult
import com.spendly.android.data.auth.PasswordResetResult
import com.spendly.android.data.auth.RegisterResult
import com.spendly.android.data.auth.SessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * JVM-side unit test covering the contract [AuthGuard] leans on
 * (ac_e1918733). Asserts the [AuthGuardViewModel] faithfully re-exposes
 * the backing [AuthRepository.authState] with the right transitions.
 *
 * The compose-level composable (that runs the `LaunchedEffect` + calls
 * `onUnauthenticated`) is exercised in
 * [com.spendly.android.ProtectedCompositeGuardInstrumentedTest] when an
 * emulator is available. The runtime for `createComposeRule` in a JVM
 * unit test requires Robolectric on the classpath, which this module
 * does not currently pull in.
 */
class AuthGuardTest {

    @Test
    fun `viewModel re-exposes repository authState transitions`() = runTest {
        val backing = MutableStateFlow<AuthState>(AuthState.Loading)
        val repo = FakeRepository(authStateFlow = backing)
        val sut = AuthGuardViewModel(repo)

        sut.authState.test {
            assertEquals(AuthState.Loading, awaitItem())
            backing.value = AuthState.Authenticated(AuthUser(id = "u1", email = "a@b.com"))
            assertEquals(
                AuthState.Authenticated(AuthUser(id = "u1", email = "a@b.com")),
                awaitItem(),
            )
            backing.value = AuthState.Unauthenticated
            assertEquals(AuthState.Unauthenticated, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private class FakeRepository(
        authStateFlow: MutableStateFlow<AuthState>,
    ) : AuthRepository {
        private val _session = MutableStateFlow<SessionState>(SessionState.SignedOut)
        override val sessionState: Flow<SessionState> = _session.asStateFlow()
        override val authState: StateFlow<AuthState> = authStateFlow.asStateFlow()

        override suspend fun register(email: String, password: String, currencyCode: String) =
            RegisterResult.Success
        override suspend fun login(email: String, password: String) = LoginResult.Success
        override suspend fun requestPasswordReset(email: String) = PasswordResetResult.Success
        override suspend fun logout() = LogoutResult.Success
    }
}
