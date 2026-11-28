package com.spendly.android.ui.forgotpw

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
class ForgotPasswordViewModelTest {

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
    fun `submit with empty email sets inline error and skips repo`() = runTest {
        var calls = 0
        val repo = countingRepo { calls++ }
        val vm = ForgotPasswordViewModel(repo)

        vm.onSubmit()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(ForgotPasswordEmailError.Invalid, state.emailError)
        assertFalse(state.isLoading)
        assertFalse(state.isSubmitted)
        assertEquals(0, calls)
    }

    @Test
    fun `submit with malformed email sets inline error and skips repo`() = runTest {
        var calls = 0
        val repo = countingRepo { calls++ }
        val vm = ForgotPasswordViewModel(repo)
        vm.onEmailChanged("not-an-email")

        vm.onSubmit()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(ForgotPasswordEmailError.Invalid, state.emailError)
        assertFalse(state.isSubmitted)
        assertEquals(0, calls)
    }

    @Test
    fun `email blur after bad input sets inline error`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.Success))
        vm.onEmailChanged("still-bad")

        vm.onEmailBlur()

        assertEquals(ForgotPasswordEmailError.Invalid, vm.state.value.emailError)
    }

    @Test
    fun `email blur after empty input sets inline error`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.Success))

        vm.onEmailBlur()

        assertEquals(ForgotPasswordEmailError.Invalid, vm.state.value.emailError)
    }

    @Test
    fun `email blur after valid input clears inline error`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.Success))
        vm.onEmailChanged("bad")
        vm.onEmailBlur()
        assertNotNull(vm.state.value.emailError)

        vm.onEmailChanged("sam@example.com")
        vm.onEmailBlur()

        assertNull(vm.state.value.emailError)
    }

    // ---- Submit happy path ------------------------------------------------

    @Test
    fun `successful submit flips isLoading then clears it and marks isSubmitted`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.Success))
        vm.onEmailChanged("sam@example.com")

        vm.onSubmit()
        // isLoading flips synchronously on the same tick onSubmit runs,
        // before the repository suspend function resumes.
        assertTrue(vm.state.value.isLoading)
        assertFalse(vm.state.value.isSubmitted)

        advanceUntilIdle()

        val state = vm.state.value
        assertFalse(state.isLoading)
        assertTrue(state.isSubmitted)
        assertNull(state.globalError)
    }

    @Test
    fun `successful submit stays on success state (no auto navigation event)`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.Success))
        vm.onEmailChanged("sam@example.com")

        vm.events.test {
            vm.onSubmit()
            advanceUntilIdle()
            // There must not be an auto-redirect event; the user chooses
            // when to leave by tapping "Back to sign in".
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(vm.state.value.isSubmitted)
    }

    // ---- Submit error paths -----------------------------------------------

    @Test
    fun `network error sets Network globalError and clears loading`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.NetworkError))
        vm.onEmailChanged("offline@spendly.test")

        vm.onSubmit()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(ForgotPasswordGlobalError.Network, state.globalError)
        assertFalse(state.isLoading)
        assertFalse(state.isSubmitted)
    }

    @Test
    fun `retry via onSubmit after network error clears global error on success`() = runTest {
        // Flips the stub mid-test so retry can succeed where the first try failed.
        var currentResult: PasswordResetResult = PasswordResetResult.NetworkError
        val repo = object : AuthRepository {
            override val sessionState: kotlinx.coroutines.flow.Flow<SessionState> =
                kotlinx.coroutines.flow.MutableStateFlow(SessionState.Authenticated)

            override suspend fun register(
                email: String,
                password: String,
                currencyCode: String,
            ): RegisterResult = error("register not used in ForgotPasswordViewModelTest")

            override suspend fun login(email: String, password: String): LoginResult =
                error("login not used in ForgotPasswordViewModelTest")

            override suspend fun requestPasswordReset(email: String): PasswordResetResult =
                currentResult

            override suspend fun logout(): LogoutResult =
                error("logout not used in ForgotPasswordViewModelTest")
        }
        val vm = ForgotPasswordViewModel(repo)
        vm.onEmailChanged("sam@example.com")

        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(ForgotPasswordGlobalError.Network, vm.state.value.globalError)

        // Simulate the user tapping the Snackbar "Retry" action which calls
        // onSubmit() again; this time the backend returns Success.
        currentResult = PasswordResetResult.Success
        vm.onSubmit()
        advanceUntilIdle()

        assertNull(vm.state.value.globalError)
        assertTrue(vm.state.value.isSubmitted)
    }

    // ---- Concurrency ------------------------------------------------------

    @Test
    fun `second submit while loading is ignored`() = runTest {
        var calls = 0
        val repo = countingRepo { calls++ }
        val vm = ForgotPasswordViewModel(repo)
        vm.onEmailChanged("sam@example.com")

        vm.onSubmit()
        vm.onSubmit()
        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(1, calls)
    }

    // ---- Edit-to-dismiss semantics ----------------------------------------

    @Test
    fun `email change clears inline + global errors (regression for PR #41 CQ major)`() =
        runTest {
            // Regression guard mirrored from SignIn: the Snackbar
            // LaunchedEffect must restart when globalError flips to null
            // or the toast would stay on screen after the user edits.
            val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.NetworkError))
            vm.onEmailChanged("offline@spendly.test")
            vm.onSubmit()
            advanceUntilIdle()
            assertEquals(ForgotPasswordGlobalError.Network, vm.state.value.globalError)

            vm.onEmailChanged("something-else@spendly.test")

            assertNull(
                "globalError must clear on edit so the Snackbar LaunchedEffect cancels",
                vm.state.value.globalError,
            )
            assertNull(vm.state.value.emailError)
        }

    @Test
    fun `onSnackbarDismissed clears global error`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.NetworkError))
        vm.onEmailChanged("offline@spendly.test")
        vm.onSubmit()
        advanceUntilIdle()
        assertNotNull(vm.state.value.globalError)

        vm.onSnackbarDismissed()

        assertNull(vm.state.value.globalError)
    }

    // ---- Back-to-sign-in --------------------------------------------------

    @Test
    fun `tapping back-to-signin link emits NavigateToSignIn`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.Success))

        vm.events.test {
            vm.onBackToSignInTapped()
            assertEquals(ForgotPasswordEvent.NavigateToSignIn, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `tapping back-to-signin from network error clears global error before navigating`() =
        runTest {
            val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.NetworkError))
            vm.onEmailChanged("offline@spendly.test")
            vm.onSubmit()
            advanceUntilIdle()
            assertNotNull(vm.state.value.globalError)

            vm.events.test {
                vm.onBackToSignInTapped()
                assertEquals(ForgotPasswordEvent.NavigateToSignIn, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            assertNull(vm.state.value.globalError)
        }

    @Test
    fun `tapping back-to-signin from success state still emits NavigateToSignIn`() = runTest {
        val vm = ForgotPasswordViewModel(stubRepo(PasswordResetResult.Success))
        vm.onEmailChanged("sam@example.com")
        vm.onSubmit()
        advanceUntilIdle()
        assertTrue(vm.state.value.isSubmitted)

        vm.events.test {
            vm.onBackToSignInTapped()
            assertEquals(ForgotPasswordEvent.NavigateToSignIn, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---- Helpers ----------------------------------------------------------

    /**
     * Anonymous [AuthRepository] that returns the supplied
     * [PasswordResetResult] from `requestPasswordReset`. Every method must be
     * stubbed (register/login via `error(...)`) so the clean build passes —
     * same lesson from commit 32e2a6e on RegisterViewModelTest.
     */
    private fun stubRepo(result: PasswordResetResult): AuthRepository =
        object : AuthRepository {
            override val sessionState: kotlinx.coroutines.flow.Flow<SessionState> =
                kotlinx.coroutines.flow.MutableStateFlow(SessionState.Authenticated)

            override suspend fun register(
                email: String,
                password: String,
                currencyCode: String,
            ): RegisterResult = error("register not used in ForgotPasswordViewModelTest")

            override suspend fun login(email: String, password: String): LoginResult =
                error("login not used in ForgotPasswordViewModelTest")

            override suspend fun requestPasswordReset(email: String): PasswordResetResult =
                result

            override suspend fun logout(): LogoutResult =
                error("logout not used in ForgotPasswordViewModelTest")
        }

    private fun countingRepo(onRequestReset: () -> Unit): AuthRepository =
        object : AuthRepository {
            override val sessionState: kotlinx.coroutines.flow.Flow<SessionState> =
                kotlinx.coroutines.flow.MutableStateFlow(SessionState.Authenticated)

            override suspend fun register(
                email: String,
                password: String,
                currencyCode: String,
            ): RegisterResult = error("register not used in ForgotPasswordViewModelTest")

            override suspend fun login(email: String, password: String): LoginResult =
                error("login not used in ForgotPasswordViewModelTest")

            override suspend fun requestPasswordReset(email: String): PasswordResetResult {
                onRequestReset()
                return PasswordResetResult.Success
            }

            override suspend fun logout(): LogoutResult =
                error("logout not used in ForgotPasswordViewModelTest")
        }
}
