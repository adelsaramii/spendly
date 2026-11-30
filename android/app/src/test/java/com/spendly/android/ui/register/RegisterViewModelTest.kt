package com.spendly.android.ui.register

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
class RegisterViewModelTest {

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
    fun `submit with empty fields sets all three inline errors`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))

        vm.onSubmit()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(EmailError.Invalid, state.emailError)
        assertEquals(PasswordError.TooShort, state.passwordError)
        assertEquals(CurrencyError.Missing, state.currencyError)
        assertFalse(state.isLoading)
    }

    @Test
    fun `submit with bad email sets only email inline error`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))
        vm.onEmailChanged("not-an-email")
        vm.onPasswordChanged("longenough")
        vm.onCurrencyChanged("USD")

        vm.onSubmit()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(EmailError.Invalid, state.emailError)
        assertNull(state.passwordError)
        assertNull(state.currencyError)
    }

    @Test
    fun `submit with too-short password sets only password inline error`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))
        vm.onEmailChanged("sam@example.com")
        vm.onPasswordChanged("short")
        vm.onCurrencyChanged("USD")

        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(PasswordError.TooShort, vm.state.value.passwordError)
    }

    @Test
    fun `email blur after bad input sets inline error`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))
        vm.onEmailChanged("still-bad")

        vm.onEmailBlur()

        assertEquals(EmailError.Invalid, vm.state.value.emailError)
    }

    @Test
    fun `currency blur before the field was ever focused sets no error`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))

        // Compose delivers an initial unfocused event on first composition.
        vm.onCurrencyBlur()

        assertNull(vm.state.value.currencyError)
        assertFalse(vm.state.value.hasAnyFieldError)
    }

    @Test
    fun `currency blur after focus with no selection sets inline error`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))

        vm.onCurrencyFocus()
        assertNull(vm.state.value.currencyError)

        vm.onCurrencyBlur()

        assertEquals(CurrencyError.Missing, vm.state.value.currencyError)
    }

    @Test
    fun `currency blur after focus with a selection sets no error`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))
        vm.onCurrencyFocus()
        vm.onCurrencyChanged("USD")

        vm.onCurrencyBlur()

        assertNull(vm.state.value.currencyError)
    }

    @Test
    fun `submit without touching currency still sets currency error`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))
        vm.onCurrencyBlur()
        vm.onEmailChanged("sam@example.com")
        vm.onPasswordChanged("longenough")

        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(CurrencyError.Missing, vm.state.value.currencyError)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `email change clears inline + global errors`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.EmailTaken))
        vm.onEmailChanged("taken@spendly.test")
        vm.onPasswordChanged("longenough")
        vm.onCurrencyChanged("USD")
        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(
            RegisterGlobalError.EmailAlreadyRegistered,
            vm.state.value.globalError,
        )

        vm.onEmailChanged("someone-else@spendly.test")

        assertNull(vm.state.value.globalError)
        assertNull(vm.state.value.emailError)
    }

    // ---- Submit happy path ------------------------------------------------

    @Test
    fun `successful submit flips isLoading and emits NavigateToDashboard`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))
        vm.onEmailChanged("sam@example.com")
        vm.onPasswordChanged("longenough")
        vm.onCurrencyChanged("USD")

        vm.events.test {
            vm.onSubmit()

            // isLoading flips on the same tick onSubmit runs.
            assertTrue(vm.state.value.isLoading)

            advanceUntilIdle()

            assertEquals(RegisterEvent.NavigateToDashboard, awaitItem())
            assertFalse(vm.state.value.isLoading)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---- Submit error paths -----------------------------------------------

    @Test
    fun `409 emits EmailAlreadyRegistered and clears loading`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.EmailTaken))
        vm.onEmailChanged("taken@spendly.test")
        vm.onPasswordChanged("longenough")
        vm.onCurrencyChanged("USD")

        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(
            RegisterGlobalError.EmailAlreadyRegistered,
            vm.state.value.globalError,
        )
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `network error emits Network globalError and clears loading`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.NetworkError))
        vm.onEmailChanged("offline@spendly.test")
        vm.onPasswordChanged("longenough")
        vm.onCurrencyChanged("USD")

        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(RegisterGlobalError.Network, vm.state.value.globalError)
        assertFalse(vm.state.value.isLoading)
    }

    // ---- Concurrency ------------------------------------------------------

    @Test
    fun `second submit while loading is ignored`() = runTest {
        var calls = 0
        val countingRepo = object : AuthRepository {
            override val sessionState: kotlinx.coroutines.flow.Flow<SessionState> =
                kotlinx.coroutines.flow.MutableStateFlow(SessionState.Authenticated)

            override suspend fun register(
                email: String,
                password: String,
                currencyCode: String,
            ): RegisterResult {
                calls++
                return RegisterResult.Success
            }

            override suspend fun login(email: String, password: String): LoginResult =
                error("login not used in RegisterViewModelTest")

            override suspend fun requestPasswordReset(email: String): PasswordResetResult =
                error("requestPasswordReset not used in RegisterViewModelTest")

            override suspend fun logout(): LogoutResult =
                error("logout not used in RegisterViewModelTest")
        }
        val vm = RegisterViewModel(countingRepo)
        vm.onEmailChanged("sam@example.com")
        vm.onPasswordChanged("longenough")
        vm.onCurrencyChanged("USD")

        vm.onSubmit()
        vm.onSubmit()
        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(1, calls)
    }

    // ---- Sign-in link -----------------------------------------------------

    @Test
    fun `tapping sign-in link emits NavigateToSignIn`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.Success))

        vm.events.test {
            vm.onSignInLinkTapped()
            assertEquals(RegisterEvent.NavigateToSignIn, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `tapping sign-in from EmailTaken state clears global error`() = runTest {
        val vm = RegisterViewModel(stubRepo(RegisterResult.EmailTaken))
        vm.onEmailChanged("taken@spendly.test")
        vm.onPasswordChanged("longenough")
        vm.onCurrencyChanged("USD")
        vm.onSubmit()
        advanceUntilIdle()
        assertNotNull(vm.state.value.globalError)

        vm.onSignInLinkTapped()

        assertNull(vm.state.value.globalError)
    }

    // ---- Helpers ----------------------------------------------------------

    private fun stubRepo(result: RegisterResult): AuthRepository =
        object : AuthRepository {
            override val sessionState: kotlinx.coroutines.flow.Flow<SessionState> =
                kotlinx.coroutines.flow.MutableStateFlow(SessionState.Authenticated)

            override suspend fun register(
                email: String,
                password: String,
                currencyCode: String,
            ): RegisterResult = result

            override suspend fun login(email: String, password: String): LoginResult =
                error("login not used in RegisterViewModelTest")

            override suspend fun requestPasswordReset(email: String): PasswordResetResult =
                error("requestPasswordReset not used in RegisterViewModelTest")

            override suspend fun logout(): LogoutResult =
                error("logout not used in RegisterViewModelTest")
        }
}
