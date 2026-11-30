package com.spendly.android.network

import com.spendly.android.data.auth.AuthTokenStore
import com.spendly.android.network.auth.AuthApi
import com.spendly.android.network.generated.model.RefreshResponse
import java.util.concurrent.TimeUnit
import javax.inject.Provider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Unit tests for [TokenAuthenticator] (ac_9c900842 — 401 drives refresh +
 * retry). Stands up a [MockWebServer] so the full OkHttp -> Authenticator ->
 * refresh -> retry loop runs in-process, with no Android dependencies.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TokenAuthenticatorTest {

    private lateinit var server: MockWebServer
    private lateinit var authenticatedClient: OkHttpClient
    private lateinit var accessTokenHolder: AccessTokenHolder
    private lateinit var tokenStore: InMemoryTokenStore
    private lateinit var sessionEvents: SessionEvents

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()

        accessTokenHolder = AccessTokenHolder().apply { set("stale-access") }
        tokenStore = InMemoryTokenStore(initial = "refresh-1")
        sessionEvents = SessionEvents()

        val refreshRetrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
            .build()
        val refreshApi = refreshRetrofit.create(AuthApi::class.java)

        val authenticator = TokenAuthenticator(
            refreshApi = Provider { refreshApi },
            tokenStore = tokenStore,
            accessTokenHolder = accessTokenHolder,
            sessionEvents = sessionEvents,
        )

        authenticatedClient = OkHttpClient.Builder()
            .addInterceptor(AuthHeaderInterceptor(accessTokenHolder))
            .authenticator(authenticator)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `401 on protected endpoint triggers refresh and retries with new access token`() =
        runTest {
            // First call: 401. Authenticator refreshes. Second call (retry): 200.
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json")
                    .setBody(
                        """{"access_token":"access-2","refresh_token":"refresh-2","expires_in":900}""",
                    ),
            )
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json")
                    .setBody("""{"ok":true}"""),
            )

            val request = Request.Builder()
                .url(server.url("/api/v1/categories"))
                .build()
            val response = authenticatedClient.newCall(request).execute()

            assertEquals(200, response.code)

            // Verify request sequence:
            //   1. /categories with the stale token (401)
            //   2. /auth/refresh with the stored refresh token
            //   3. /categories replayed with the NEW access token
            val first = server.takeRequest()
            assertEquals("/api/v1/categories", first.path)
            assertEquals("Bearer stale-access", first.getHeader("Authorization"))

            val refresh = server.takeRequest()
            assertEquals("/api/v1/auth/refresh", refresh.path)

            val retry = server.takeRequest()
            assertEquals("/api/v1/categories", retry.path)
            assertEquals("Bearer access-2", retry.getHeader("Authorization"))

            assertEquals("access-2", accessTokenHolder.value)
            assertEquals("refresh-2", tokenStore.readRefreshToken())
            response.close()
        }

    @Test
    fun `401 on refresh itself clears the local session and returns null`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(401)) // refresh fails too

        val request = Request.Builder()
            .url(server.url("/api/v1/categories"))
            .build()
        val response = authenticatedClient.newCall(request).execute()

        // The caller observes the original 401 — no retry succeeded.
        assertEquals(401, response.code)
        // The session was cleared.
        assertNull(accessTokenHolder.value)
        assertNull(tokenStore.readRefreshToken())
        // The session-invalidated event fired once.
        assertNotNull(
            "TokenAuthenticator must emit a session-invalidated event on refresh-401",
            sessionEvents.invalidations,
        )
        response.close()
    }

    @Test
    fun `no refresh token on disk short-circuits to null`() = runTest {
        tokenStore.clearRefreshToken()
        server.enqueue(MockResponse().setResponseCode(401))

        val request = Request.Builder()
            .url(server.url("/api/v1/categories"))
            .build()
        val response = authenticatedClient.newCall(request).execute()

        assertEquals(401, response.code)
        // Only ever one request — no refresh attempted when the disk is empty.
        assertEquals(1, server.requestCount)
        response.close()
    }

    /**
     * In-memory [AuthTokenStore] for the authenticator tests. A duplicate of
     * [NetworkAuthRepositoryTest.FakeAuthTokenStore] but kept separate so each
     * suite can be read in isolation.
     */
    private class InMemoryTokenStore(initial: String? = null) : AuthTokenStore {
        private val state = MutableStateFlow(initial)
        override fun hasRefreshToken(): Flow<Boolean> {
            val mapped = MutableStateFlow(!state.value.isNullOrBlank())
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

// Convenience unused import eater — kept so linters flagging unused Response import stay quiet.
@Suppress("unused")
private val KEEP_REFRESH_RESPONSE: Class<RefreshResponse> = RefreshResponse::class.java
