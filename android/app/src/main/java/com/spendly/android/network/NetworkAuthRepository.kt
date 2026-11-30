package com.spendly.android.network

import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.AuthState
import com.spendly.android.data.auth.AuthTokenStore
import com.spendly.android.data.auth.AuthUser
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
import com.spendly.android.network.generated.model.RegisterRequest
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Real [AuthRepository] backed by the /api/v1/auth/{register,login,refresh,logout,forgot-password} endpoints.
 *
 * ## Lifecycle
 *
 * On construction (singleton, process-scoped) the repo hydrates its
 * [authState]: reads the persisted refresh token, exchanges it for a fresh
 * access token, and transitions to either [AuthState.Authenticated] or
 * [AuthState.Unauthenticated]. Until the hydrate call resolves,
 * `authState.value` is [AuthState.Loading] — the navigation guard /
 * splash shows a loading surface during this window instead of flashing
 * the Sign-in screen on every warm start.
 *
 * ## Persistence contract (ac_ded47862)
 *
 * On a successful [login] / [register] / [refresh] the fresh refresh token
 * is written to DataStore before the state flips to `Authenticated`. This
 * guarantees that a process kill mid-login (very rare) leaves the device
 * in a state that can still be recovered on next launch.
 *
 * ## 401 recovery (ac_9c900842)
 *
 * The OkHttpClient this repo talks through is wired with
 * [TokenAuthenticator], so an expired access token on any endpoint rotates
 * the refresh and retries once. When the refresh itself returns 401,
 * [TokenAuthenticator] clears the session via [SessionEvents.invalidations]
 * and this repo flips to [AuthState.Unauthenticated] — the compose guard
 * then bounces to Sign-in.
 */
@Singleton
class NetworkAuthRepository @Inject constructor(
    private val authApi: AuthApi,
    private val tokenStore: AuthTokenStore,
    private val accessTokenHolder: AccessTokenHolder,
    private val sessionEvents: SessionEvents,
    @Named("network.applicationScope") private val applicationScope: CoroutineScope,
) : AuthRepository {

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.SignedOut)
    override val sessionState: Flow<SessionState> = _sessionState.asStateFlow()

    init {
        applicationScope.launch { hydrate() }
        applicationScope.launch {
            sessionEvents.invalidations.collect { markSignedOut() }
        }
    }

    /** Observable analogue of [AuthTokenStore.hasRefreshToken] — exposed for tests. */
    internal fun refreshTokenPresence(): Flow<Boolean> =
        tokenStore.hasRefreshToken().map { it }

    /**
     * Cold-start probe: if we have a refresh token on disk, exchange it
     * for a token pair; otherwise transition straight to Unauthenticated.
     * Called from the init block on the application scope so a slow
     * network does not block anything that depends on this singleton.
     */
    private suspend fun hydrate() {
        val stored = tokenStore.readRefreshToken()
        if (stored.isNullOrBlank()) {
            markSignedOut()
            return
        }
        val response = runCatching {
            authApi.refresh(RefreshRequest(refreshToken = stored))
        }.onFailure { logNetworkFailure("auth/refresh (hydrate)", it) }.getOrNull()

        when {
            response == null -> {
                // Network dropped — keep the refresh token and stay in a
                // signed-out limbo until the user retries from Sign-in.
                // We deliberately do not strand authState in Loading because
                // the UI needs to render something.
                markSignedOut()
            }
            response.isSuccessful -> {
                val body = response.body()
                if (body == null) {
                    markSignedOut()
                } else {
                    accessTokenHolder.set(body.accessToken)
                    tokenStore.writeRefreshToken(body.refreshToken)
                    // The refresh endpoint does not return the user object;
                    // we hold a placeholder until a subsequent /me call
                    // (or a fresh login) populates it. The AuthUser id is
                    // known to the server via the JWT sub claim.
                    _authState.value = AuthState.Authenticated(UNKNOWN_USER)
                    _sessionState.value = SessionState.Authenticated
                }
            }
            response.code() == HTTP_UNAUTHORIZED -> {
                tokenStore.clearRefreshToken()
                markSignedOut()
            }
            else -> {
                // Server 5xx — same posture as a network drop.
                markSignedOut()
            }
        }
    }

    private fun markSignedOut() {
        accessTokenHolder.clear()
        _authState.value = AuthState.Unauthenticated
        _sessionState.value = SessionState.SignedOut
    }

    override suspend fun register(
        email: String,
        password: String,
        currencyCode: String,
    ): RegisterResult {
        val response = try {
            authApi.register(RegisterRequest(email = email, password = password))
        } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
            logNetworkFailure("auth/register", throwable)
            return RegisterResult.NetworkError
        }
        return when {
            response.isSuccessful -> {
                val body = response.body() ?: return RegisterResult.NetworkError
                acceptAuthResponse(body)
                RegisterResult.Success
            }
            response.code() == HTTP_CONFLICT -> RegisterResult.EmailTaken
            else -> RegisterResult.NetworkError
        }
    }

    override suspend fun login(email: String, password: String): LoginResult {
        val response = try {
            authApi.login(LoginRequest(email = email, password = password))
        } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
            logNetworkFailure("auth/login", throwable)
            return LoginResult.NetworkError
        }
        return when {
            response.isSuccessful -> {
                val body = response.body() ?: return LoginResult.NetworkError
                acceptAuthResponse(body)
                LoginResult.Success
            }
            response.code() == HTTP_UNAUTHORIZED -> LoginResult.InvalidCredentials
            else -> LoginResult.NetworkError
        }
    }

    override suspend fun requestPasswordReset(email: String): PasswordResetResult {
        val response = try {
            authApi.forgotPassword(ForgotPasswordRequest(email = email))
        } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
            logNetworkFailure("auth/forgot-password", throwable)
            return PasswordResetResult.NetworkError
        }
        // Server always returns 202 regardless of whether the email exists —
        // the account-enumeration guard. Treat anything in the 2xx range as
        // success; everything else is a transient failure.
        return if (response.isSuccessful) PasswordResetResult.Success
        else PasswordResetResult.NetworkError
    }

    override suspend fun logout(): LogoutResult {
        val stored = tokenStore.readRefreshToken()
        val response = if (stored.isNullOrBlank()) {
            null
        } else {
            try {
                authApi.logout(LogoutRequest(refreshToken = stored))
            } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
                logNetworkFailure("auth/logout", throwable)
                null
            }
        }
        return try {
            tokenStore.clearRefreshToken()
            markSignedOut()
            // The server returns 204 on success and is idempotent for malformed
            // or already-revoked tokens. A null response (network drop) still
            // succeeds locally — same posture as the PWA.
            if (response != null && !response.isSuccessful && response.code() >= HTTP_INTERNAL_ERROR) {
                LogoutResult.NetworkError
            } else {
                LogoutResult.Success
            }
        } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
            logNetworkFailure("auth/logout (clear local session)", throwable)
            LogoutResult.NetworkError
        }
    }

    private suspend fun acceptAuthResponse(body: AuthResponse) {
        accessTokenHolder.set(body.accessToken)
        tokenStore.writeRefreshToken(body.refreshToken)
        _authState.value = AuthState.Authenticated(body.user.toAuthUser())
        _sessionState.value = SessionState.Authenticated
    }

    private fun com.spendly.android.network.generated.model.User.toAuthUser(): AuthUser =
        AuthUser(id = id.toString(), email = email)

    companion object {
        /**
         * Name of the application-scoped [CoroutineScope] injected by Hilt.
         * Public so the DI module can reference the same string.
         */
        const val APPLICATION_SCOPE: String = "network.applicationScope"

        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_CONFLICT = 409
        private const val HTTP_INTERNAL_ERROR = 500

        private val UNKNOWN_USER: AuthUser = AuthUser(id = "", email = "")
    }
}
