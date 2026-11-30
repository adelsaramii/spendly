package com.spendly.android.network

import com.spendly.android.data.auth.AuthTokenStore
import com.spendly.android.network.auth.AuthApi
import com.spendly.android.network.generated.model.RefreshRequest
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * OkHttp [Authenticator] that recovers from an expired access token by
 * rotating the refresh token and retrying the original request once with
 * the new access token.
 *
 * ## Contract (ac_9c900842)
 *
 * 1. A 401 on any authenticated endpoint triggers this authenticator.
 * 2. Multiple concurrent 401s share one refresh call — serialized through
 *    `synchronized(lock)`. The second thread observes the token that the
 *    first thread already fetched and retries immediately (fast path),
 *    rather than firing a second refresh.
 * 3. If the refresh call itself returns 401 (expired/revoked refresh token),
 *    the on-disk refresh token is cleared, the in-memory access token is
 *    nulled, and `null` is returned so the 401 bubbles to the caller —
 *    which observes [com.spendly.android.network.NetworkAuthRepository]'s
 *    `authState` flipping to `Unauthenticated` and routes to Sign-in.
 * 4. Exactly one retry per original request. OkHttp invokes
 *    [authenticate] in a loop as long as we return a new request and the
 *    response still comes back 401; we guard against the loop by counting
 *    `priorResponse` links.
 *
 * [refreshApi] is a Provider because the Hilt graph has to break a cycle:
 * the authenticated OkHttpClient depends on this class, which (for refresh
 * only) needs a *separate* un-authenticated AuthApi. The Provider lets
 * Dagger finish wiring before the chain resolves.
 */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val refreshApi: Provider<AuthApi>,
    private val tokenStore: AuthTokenStore,
    private val accessTokenHolder: AccessTokenHolder,
    private val sessionEvents: SessionEvents,
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        // Guard: at most one retry per original request. `priorResponse`
        // chains every response OkHttp has already seen for this request;
        // if we're already past the first retry, surrender.
        if (responseCount(response) >= MAX_RETRIES) {
            return null
        }

        val staleAccessToken = extractBearer(response.request)

        synchronized(lock) {
            val currentAccessToken = accessTokenHolder.value

            // Fast path: another thread already refreshed while we were
            // waiting for the lock. Replay with the new token.
            if (currentAccessToken != null && currentAccessToken != staleAccessToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $currentAccessToken")
                    .build()
            }

            val refreshToken = runBlocking { tokenStore.readRefreshToken() }
                ?: return null.also { clearLocalSession() }

            val newTokenPair = try {
                runBlocking {
                    refreshApi.get().refresh(RefreshRequest(refreshToken = refreshToken))
                }
            } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
                logNetworkFailure("auth/refresh (authenticator)", throwable)
                // Network dropped during refresh — leave the local session
                // untouched (the user might come back online). Returning
                // null bubbles the original 401 to the caller.
                return null
            }

            if (!newTokenPair.isSuccessful) {
                // 401 on the refresh itself means the refresh token is
                // expired or revoked. Clear the session so the next
                // navigation lands on Sign-in.
                if (newTokenPair.code() == HTTP_UNAUTHORIZED) {
                    clearLocalSession()
                }
                return null
            }

            val body = newTokenPair.body() ?: return null.also { clearLocalSession() }
            accessTokenHolder.set(body.accessToken)
            runBlocking { tokenStore.writeRefreshToken(body.refreshToken) }

            return response.request.newBuilder()
                .header("Authorization", "Bearer ${body.accessToken}")
                .build()
        }
    }

    private fun clearLocalSession() {
        accessTokenHolder.clear()
        runBlocking { tokenStore.clearRefreshToken() }
        sessionEvents.emitSessionInvalidated()
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    private fun extractBearer(request: Request): String? {
        val header = request.header("Authorization") ?: return null
        return header.removePrefix("Bearer ").takeIf { it != header }
    }

    private companion object {
        const val MAX_RETRIES = 2
        const val HTTP_UNAUTHORIZED = 401
    }
}
