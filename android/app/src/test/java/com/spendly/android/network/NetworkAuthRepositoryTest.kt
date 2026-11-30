package com.spendly.android.network

import app.cash.turbine.test
import com.spendly.android.data.auth.AuthState
import com.spendly.android.data.auth.AuthTokenStore
import com.spendly.android.data.auth.LoginResult
import com.spendly.android.data.auth.LogoutResult
import com.spendly.android.data.auth.PasswordResetResult
import com.spendly.android.data.auth.RegisterResult
import com.spendly.android.data.auth.SessionState
import com.spendly.android.network.auth.AuthApi
import com.spendly.android.network.generated.model.AuthResponse
import com.spendly.android.network.generated.model.ForgotPasswordRequest
import com.spendly.android.network.generated.model.LoginRequest
import com.spendly.android.network.generated.model.LogoutRequest
import com.spendly.android.network.generated.model.RefreshRequest
import com.spendly.android.network.generated.model.RefreshResponse
import com.spendly.android.network.generated.model.RegisterRequest
import com.spendly.android.network.generated.model.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Tests for [NetworkAuthRepository]. Replaces the HTTP boundary with a
 * deterministic in-process [FakeAuthApi], and the DataStore boundary with
 * an in-memory [FakeAuthTokenStore]. Together they let us assert:
 *
 *  - Login/register success writes the refresh token to DataStore and
 *    publishes [AuthState.Authenticated] (ac_ded47862).
 *  - Login 401 -> [LoginResult.InvalidCredentials] and NO token write.
 *  - Refresh rotation during logout surfaces [LogoutResult.Success]
 *    and clears the token.
 *  - [SessionEvents.emitSessionInvalidated] flips [AuthState] to
 *    `Unauthenticated` (ac_e1918733 — guard integration).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NetworkAuthRepositoryTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Test
    fun `login success stores refresh token and flips authState to Authenticated`() =
        runTest(testDispatcher) {
            val api = FakeAuthApi(
                loginResponse = Response.success(sampleAuthResponse("access-1", "refresh-1")),
            )
            val store = FakeAuthTokenStore()
            val holder = AccessTokenHolder()
            val sut = buildRepository(api, store, holder, backgroundScope)
            advanceUntilIdle()

            val result = sut.login(email = "user@example.com", password = "secret")
            advanceUntilIdle()

            assertEquals(LoginResult.Success, result)
            assertEquals("access-1", holder.value)
            assertEquals("refresh-1", store.readRefreshToken())
            val state = sut.authState.value
            assertTrue(
                "After successful login authState must be Authenticated; was $state",
                state is AuthState.Authenticated,
            )
            assertEquals("user@example.com", (state as AuthState.Authenticated).user.email)
        }

    @Test
    fun `login 401 surfaces InvalidCredentials and does not persist a token`() =
        runTest(testDispatcher) {
            val api = FakeAuthApi(
                loginResponse = Response.error(
                    401,
                    """{"error":"invalid_credentials","message":"","timestamp":""}"""
                        .toResponseBody("application/json".toMediaType()),
                ),
            )
            val store = FakeAuthTokenStore()
            val holder = AccessTokenHolder()
            val sut = buildRepository(api, store, holder, backgroundScope)
            advanceUntilIdle()

            val result = sut.login(email = "user@example.com", password = "wrong")
            advanceUntilIdle()

            assertEquals(LoginResult.InvalidCredentials, result)
            assertNull(holder.value)
            assertNull(store.readRefreshToken())
        }

    @Test
    fun `register 409 surfaces EmailTaken`() = runTest(testDispatcher) {
        val api = FakeAuthApi(
            registerResponse = Response.error(
                409,
                """{"error":"email_taken","message":"","timestamp":""}"""
                    .toResponseBody("application/json".toMediaType()),
            ),
        )
        val store = FakeAuthTokenStore()
        val sut = buildRepository(api, store, AccessTokenHolder(), backgroundScope)
        advanceUntilIdle()

        val result = sut.register("taken@example.com", "pw12345678", "USD")
        advanceUntilIdle()

        assertEquals(RegisterResult.EmailTaken, result)
        assertNull(store.readRefreshToken())
    }

    /**
     * Regression for the device failure where a 201 from /auth/register was
     * shown as a network error: the body goes over real HTTP (MockWebServer)
     * through Retrofit with the app's own Json, so a DTO the Json cannot
     * decode makes this test fail the same way the device did.
     */
    @Test
    fun `register 201 over HTTP decodes the body and flips authState to Authenticated`() =
        runTest(testDispatcher) {
            val server = MockWebServer()
            server.enqueue(
                MockResponse()
                    .setResponseCode(201)
                    .setHeader("Content-Type", "application/json")
                    .setBody(
                        """{"user":{"id":"6635dc12-984f-4095-a07a-ca3513c38b32","email":"qa@example.com"},""" +
                            """"access_token":"fake-access-token",""" +
                            """"refresh_token":"fake-refresh-token","expires_in":900}""",
                    ),
            )
            server.start()
            try {
                val api = Retrofit.Builder()
                    .baseUrl(server.url("/"))
                    .addConverterFactory(
                        NetworkModule.provideJson()
                            .asConverterFactory("application/json".toMediaType()),
                    )
                    .build()
                    .create(AuthApi::class.java)
                val store = FakeAuthTokenStore()
                val holder = AccessTokenHolder()
                val sut = buildRepository(api, store, holder, backgroundScope)
                advanceUntilIdle()

                val result = sut.register("qa@example.com", "pw12345678", "EUR")
                advanceUntilIdle()

                assertEquals(RegisterResult.Success, result)
                assertEquals("fake-access-token", holder.value)
                assertEquals("fake-refresh-token", store.readRefreshToken())
                val state = sut.authState.value
                assertTrue(
                    "After a 201 register authState must be Authenticated; was $state",
                    state is AuthState.Authenticated,
                )
                assertEquals(
                    "6635dc12-984f-4095-a07a-ca3513c38b32",
                    (state as AuthState.Authenticated).user.id,
                )
                assertEquals("/api/v1/auth/register", server.takeRequest().path)
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `register keeps NetworkError when the call throws and persists nothing`() =
        runTest(testDispatcher) {
            val api = object : AuthApi by FakeAuthApi() {
                override suspend fun register(body: RegisterRequest): Response<AuthResponse> =
                    throw SerializationException("decode failed")
            }
            val store = FakeAuthTokenStore()
            val holder = AccessTokenHolder()
            val sut = buildRepository(api, store, holder, backgroundScope)
            advanceUntilIdle()

            val result = sut.register("qa@example.com", "pw12345678", "EUR")
            advanceUntilIdle()

            assertEquals(RegisterResult.NetworkError, result)
            assertNull(holder.value)
            assertNull(store.readRefreshToken())
        }

    @Test
    fun `logout clears refresh token and authState`() = runTest(testDispatcher) {
        val api = FakeAuthApi(logoutResponse = Response.success(Unit))
        val store = FakeAuthTokenStore(initial = "refresh-abc")
        val holder = AccessTokenHolder().apply { set("access-abc") }
        val sut = buildRepository(api, store, holder, backgroundScope)
        advanceUntilIdle()

        val result = sut.logout()
        advanceUntilIdle()

        assertEquals(LogoutResult.Success, result)
        assertNull(store.readRefreshToken())
        assertNull(holder.value)
        assertEquals(AuthState.Unauthenticated, sut.authState.value)
    }

    @Test
    fun `forgotPassword 202 returns Success even with empty body`() =
        runTest(testDispatcher) {
            val api = FakeAuthApi(forgotResponse = Response.success(Unit))
            val sut = buildRepository(api, FakeAuthTokenStore(), AccessTokenHolder(), backgroundScope)
            advanceUntilIdle()

            val result = sut.requestPasswordReset("any@example.com")

            assertEquals(PasswordResetResult.Success, result)
        }

    @Test
    fun `sessionInvalidated event flips authState to Unauthenticated`() =
        runTest(testDispatcher) {
            // Hydrate must succeed so the repo starts Authenticated; then
            // the session-invalidation signal must flip it to Unauthenticated.
            val api = FakeAuthApi(
                refreshResponse = Response.success(
                    RefreshResponse(
                        accessToken = "access-new",
                        refreshToken = "refresh-new",
                        expiresIn = 900L,
                    ),
                ),
            )
            val store = FakeAuthTokenStore(initial = "refresh-abc")
            val holder = AccessTokenHolder().apply { set("access-abc") }
            val events = SessionEvents()
            val sut = NetworkAuthRepository(
                authApi = api,
                tokenStore = store,
                accessTokenHolder = holder,
                sessionEvents = events,
                applicationScope = backgroundScope,
            )
            advanceUntilIdle()

            assertTrue(
                "Hydrate must land on Authenticated before invalidation; was ${sut.authState.value}",
                sut.authState.value is AuthState.Authenticated,
            )

            events.emitSessionInvalidated()
            advanceUntilIdle()

            assertEquals(AuthState.Unauthenticated, sut.authState.value)
        }

    @Test
    fun `sessionState emits Authenticated after successful login`() =
        runTest(testDispatcher) {
            val api = FakeAuthApi(
                loginResponse = Response.success(sampleAuthResponse("a", "r")),
            )
            val sut = buildRepository(api, FakeAuthTokenStore(), AccessTokenHolder(), backgroundScope)
            advanceUntilIdle()

            sut.sessionState.test {
                // Initial value is SignedOut (set in the repo init block).
                assertEquals(SessionState.SignedOut, awaitItem())
                sut.login("user@example.com", "pw")
                advanceUntilIdle()
                assertEquals(SessionState.Authenticated, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    // ----- fixtures --------------------------------------------------------

    private fun buildRepository(
        api: AuthApi,
        store: AuthTokenStore,
        holder: AccessTokenHolder,
        scope: CoroutineScope,
    ): NetworkAuthRepository = NetworkAuthRepository(
        authApi = api,
        tokenStore = store,
        accessTokenHolder = holder,
        sessionEvents = SessionEvents(),
        applicationScope = scope,
    )

    private fun sampleAuthResponse(access: String, refresh: String): AuthResponse =
        AuthResponse(
            accessToken = access,
            refreshToken = refresh,
            expiresIn = 900L,
            user = User(
                id = java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"),
                email = "user@example.com",
            ),
        )

    /**
     * Minimal [AuthApi] fake. Every call returns the pre-canned response set
     * at construction, or a 500 if none was configured — surfaces mis-wiring
     * as a test failure instead of a null-pointer later.
     */
    private class FakeAuthApi(
        private val registerResponse: Response<AuthResponse>? = null,
        private val loginResponse: Response<AuthResponse>? = null,
        private val refreshResponse: Response<RefreshResponse>? = null,
        private val logoutResponse: Response<Unit>? = null,
        private val forgotResponse: Response<Unit>? = null,
    ) : AuthApi {
        override suspend fun register(body: RegisterRequest): Response<AuthResponse> =
            registerResponse ?: error500("register")

        override suspend fun login(body: LoginRequest): Response<AuthResponse> =
            loginResponse ?: error500("login")

        override suspend fun refresh(body: RefreshRequest): Response<RefreshResponse> =
            refreshResponse ?: error500("refresh")

        override suspend fun logout(body: LogoutRequest): Response<Unit> =
            logoutResponse ?: error500("logout")

        override suspend fun forgotPassword(body: ForgotPasswordRequest): Response<Unit> =
            forgotResponse ?: error500("forgotPassword")

        private fun <T> error500(label: String): Response<T> = Response.error(
            500,
            """{"error":"stub_missing","message":"$label","timestamp":""}"""
                .toResponseBody("application/json".toMediaType()),
        )
    }

    private class FakeAuthTokenStore(initial: String? = null) : AuthTokenStore {
        private val state = MutableStateFlow(initial)

        override fun hasRefreshToken(): Flow<Boolean> {
            val mapped = MutableStateFlow(!state.value.isNullOrBlank())
            // Keep it in sync for test lifetime
            return mapped.asStateFlow()
        }

        override suspend fun readRefreshToken(): String? = state.value

        override suspend fun writeRefreshToken(token: String) {
            state.value = token
        }

        override suspend fun clearRefreshToken() {
            state.value = null
        }
    }
}
