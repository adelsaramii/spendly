package com.spendly.android.ui.signin

import app.cash.turbine.test
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.LoginResult
import com.spendly.android.data.auth.LogoutResult
import com.spendly.android.data.auth.PasswordResetResult
import com.spendly.android.data.auth.RegisterResult
import com.spendly.android.data.auth.SessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ---- Validation -------------------------------------------------------

    @Test
    fun `submit with empty fields sets both inline errors and skips repo`() = runTest {
        var calls = 0
        val repo = countingRepo { calls++ }
        val vm = SignInViewModel(repo)

        vm.onSubmit()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(SignInEmailError.Empty, state.emailError)
        assertEquals(SignInPasswordError.Empty, state.passwordError)
        assertFalse(state.isLoading)
        assertEquals(0, calls)
    }

    @Test
    fun `submit with empty email only sets email inline error`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.Success))
        vm.onPasswordChanged("password123")

        vm.onSubmit()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(SignInEmailError.Empty, state.emailError)
        assertNull(state.passwordError)
        assertFalse(state.isLoading)
    }

    @Test
    fun `submit with empty password only sets password inline error`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.Success))
        vm.onEmailChanged("valid@spendly.test")

        vm.onSubmit()
        advanceUntilIdle()

        val state = vm.state.value
        assertNull(state.emailError)
        assertEquals(SignInPasswordError.Empty, state.passwordError)
    }

    @Test
    fun `email blur after empty input sets inline error`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.Success))

        vm.onEmailBlur()

        assertEquals(SignInEmailError.Empty, vm.state.value.emailError)
    }

    @Test
    fun `email change clears inline + global errors`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.InvalidCredentials))
        vm.onEmailChanged("someone@spendly.test")
        vm.onPasswordChanged("wrong-password")
        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(
            SignInGlobalError.InvalidCredentials,
            vm.state.value.globalError,
        )

        vm.onEmailChanged("someone-else@spendly.test")

        assertNull(vm.state.value.globalError)
        assertNull(vm.state.value.emailError)
    }

    @Test
    fun `password change clears inline + global errors`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.InvalidCredentials))
        vm.onEmailChanged("someone@spendly.test")
        vm.onPasswordChanged("wrong-password")
        vm.onSubmit()
        advanceUntilIdle()
        assertNotNull(vm.state.value.globalError)

        vm.onPasswordChanged("new-password")

        assertNull(vm.state.value.globalError)
        assertNull(vm.state.value.passwordError)
    }

    // ---- Submit happy path ------------------------------------------------

    @Test
    fun `successful submit flips isLoading and emits NavigateToDashboard`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.Success))
        vm.onEmailChanged("valid@spendly.test")
        vm.onPasswordChanged("password123")

        vm.events.test {
            vm.onSubmit()

            // isLoading flips on the same tick onSubmit runs.
            assertTrue(vm.state.value.isLoading)

            advanceUntilIdle()

            assertEquals(SignInEvent.NavigateToDashboard, awaitItem())
            assertFalse(vm.state.value.isLoading)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---- Submit error paths -----------------------------------------------

    @Test
    fun `401 emits InvalidCredentials global error and clears loading`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.InvalidCredentials))
        vm.onEmailChanged("wrong@spendly.test")
        vm.onPasswordChanged("wrong-password")

        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(
            SignInGlobalError.InvalidCredentials,
            vm.state.value.globalError,
        )
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `network error emits Network global error and clears loading`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.NetworkError))
        vm.onEmailChanged("network@fail.test")
        vm.onPasswordChanged("password123")

        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(SignInGlobalError.Network, vm.state.value.globalError)
        assertFalse(vm.state.value.isLoading)
    }

    // ---- Concurrency ------------------------------------------------------

    @Test
    fun `second submit while loading is ignored`() = runTest {
        var calls = 0
        val repo = countingRepo { calls++ }
        val vm = SignInViewModel(repo)
        vm.onEmailChanged("valid@spendly.test")
        vm.onPasswordChanged("password123")

        vm.onSubmit()
        vm.onSubmit()
        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(1, calls)
    }

    // ---- Snackbar / retry -------------------------------------------------

    @Test
    fun `retry via onSubmit after 401 clears global error and re-attempts`() = runTest {
        // Flips the stub mid-test so retry can succeed where the first try failed.
        var currentResult: LoginResult = LoginResult.InvalidCredentials
        val repo = object : AuthRepository {
            override val sessionState: kotlinx.coroutines.flow.Flow<SessionState> =
                kotlinx.coroutines.flow.MutableStateFlow(SessionState.Authenticated)

            override suspend fun register(
                email: String,
                password: String,
                currencyCode: String,
            ): RegisterResult = RegisterResult.Success

            override suspend fun login(email: String, password: String): LoginResult =
                currentResult

            override suspend fun requestPasswordReset(email: String): PasswordResetResult =
                error("requestPasswordReset not used in SignInViewModelTest")

            override suspend fun logout(): LogoutResult =
                error("logout not used in SignInViewModelTest")
        }
        val vm = SignInViewModel(repo)
        vm.onEmailChanged("valid@spendly.test")
        vm.onPasswordChanged("password123")

        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(
            SignInGlobalError.InvalidCredentials,
            vm.state.value.globalError,
        )

        // Simulate the user tapping the Snackbar "Retry" action which calls
        // onSubmit() again; this time the backend returns Success.
        currentResult = LoginResult.Success
        vm.events.test {
            vm.onSubmit()
            advanceUntilIdle()
            assertEquals(SignInEvent.NavigateToDashboard, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(vm.state.value.globalError)
    }

    @Test
    fun `401 snackbar dismisses when user edits email (regression for PR #41 CQ major)`() =
        runTest {
            // Regression guard for the Snackbar-stays-visible bug fixed in the
            // PR #41 CQ review: the Composable binds Snackbar visibility to
            // `uiState.globalError` via a keyed LaunchedEffect, so this test
            // asserts the key actually transitions back to null the moment the
            // user types. Without that transition the LaunchedEffect would not
            // restart and the Snackbar would stay on screen.
            val vm = SignInViewModel(stubLoginRepo(LoginResult.InvalidCredentials))
            vm.onEmailChanged("wrong@spendly.test")
            vm.onPasswordChanged("wrong-password")
            vm.onSubmit()
            advanceUntilIdle()
            assertEquals(
                SignInGlobalError.InvalidCredentials,
                vm.state.value.globalError,
            )

            vm.onEmailChanged("wrong@spendly.test!")

            assertNull(
                "globalError must clear on edit so the Snackbar LaunchedEffect cancels",
                vm.state.value.globalError,
            )
        }

    @Test
    fun `401 snackbar dismisses when user edits password (regression for PR #41 CQ major)`() =
        runTest {
            val vm = SignInViewModel(stubLoginRepo(LoginResult.InvalidCredentials))
            vm.onEmailChanged("wrong@spendly.test")
            vm.onPasswordChanged("wrong-password")
            vm.onSubmit()
            advanceUntilIdle()
            assertNotNull(vm.state.value.globalError)

            vm.onPasswordChanged("wrong-password-again")

            assertNull(
                "globalError must clear on edit so the Snackbar LaunchedEffect cancels",
                vm.state.value.globalError,
            )
        }

    @Test
    fun `onSnackbarDismissed clears global error`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.InvalidCredentials))
        vm.onEmailChanged("x@spendly.test")
        vm.onPasswordChanged("wrong")
        vm.onSubmit()
        advanceUntilIdle()
        assertNotNull(vm.state.value.globalError)

        vm.onSnackbarDismissed()

        assertNull(vm.state.value.globalError)
    }

    // ---- Links ------------------------------------------------------------

    @Test
    fun `tapping forgot-password link emits NavigateToForgotPassword`() = runTest {
        val vm = SignInViewModel(stubLoginRepo(LoginResult.Success))

        vm.events.test {
            vm.onForgotPasswordTapped()
            assertEquals(SignInEvent.NavigateToForgotPassword, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `tapping create-account link emits NavigateToRegister and clears global error`() =
        runTest {
            val vm = SignInViewModel(stubLoginRepo(LoginResult.InvalidCredentials))
            vm.onEmailChanged("x@spendly.test")
            vm.onPasswordChanged("wrong")
            vm.onSubmit()
            advanceUntilIdle()
            assertNotNull(vm.state.value.globalError)

            vm.events.test {
                vm.onCreateAccountTapped()
                assertEquals(SignInEvent.NavigateToRegister, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            assertNull(vm.state.value.globalError)
        }

    // ---- Helpers ----------------------------------------------------------

    private fun stubLoginRepo(result: LoginResult): AuthRepository =
        object : AuthRepository {
            override val sessionState: kotlinx.coroutines.flow.Flow<SessionState> =
                kotlinx.coroutines.flow.MutableStateFlow(SessionState.Authenticated)

            override suspend fun register(
                email: String,
                password: String,
                currencyCode: String,
            ): RegisterResult = RegisterResult.Success

            override suspend fun login(email: String, password: String): LoginResult =
                result

            override suspend fun requestPasswordReset(email: String): PasswordResetResult =
                error("requestPasswordReset not used in SignInViewModelTest")

            override suspend fun logout(): LogoutResult =
                error("logout not used in SignInViewModelTest")
        }

    private fun countingRepo(onLogin: () -> Unit): AuthRepository =
        object : AuthRepository {
            override val sessionState: kotlinx.coroutines.flow.Flow<SessionState> =
                kotlinx.coroutines.flow.MutableStateFlow(SessionState.Authenticated)

            override suspend fun register(
                email: String,
                password: String,
                currencyCode: String,
            ): RegisterResult = RegisterResult.Success

            override suspend fun login(email: String, password: String): LoginResult {
                onLogin()
                return LoginResult.Success
            }

            override suspend fun requestPasswordReset(email: String): PasswordResetResult =
                error("requestPasswordReset not used in SignInViewModelTest")

            override suspend fun logout(): LogoutResult =
                error("logout not used in SignInViewModelTest")
        }
}
