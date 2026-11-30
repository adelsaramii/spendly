package com.spendly.android.data.auth

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stub [AuthRepository] used while the real backend wiring lands.
 *
 * Behaviour is deterministic so Paparazzi and unit tests can exercise every
 * state path without a running server.
 *
 * Register:
 *  - `taken@spendly.test`     → [RegisterResult.EmailTaken]
 *  - `offline@spendly.test`   → [RegisterResult.NetworkError]
 *  - anything else            → [RegisterResult.Success] after a short delay
 *
 * Login:
 *  - `valid@spendly.test` + `password123` → [LoginResult.Success]
 *  - any email == `network@fail.test`     → [LoginResult.NetworkError]
 *  - anything else                        → [LoginResult.InvalidCredentials]
 *
 * Logout:
 *  - Clears [AuthTokenStore] and flips the [sessionState] to SignedOut.
 *  - Returns [LogoutResult.Success] after the simulated latency.
 *  - If the backing [AuthTokenStore.clearRefreshToken] throws, the
 *    exception is caught and surfaced as [LogoutResult.NetworkError]
 *    so the dialog can keep the retry button enabled.
 *
 * The 400 ms simulated latency is small enough to keep the Register / Sign-in
 * screens responsive on a device, but long enough that the loading state is
 * observable to users and screenshot tests.
 */
@Singleton
class InMemoryAuthRepository @Inject constructor(
    private val authTokenStore: AuthTokenStore,
) : AuthRepository {

    private val _sessionState =
        MutableStateFlow<SessionState>(SessionState.Authenticated)

    override val sessionState: Flow<SessionState> = _sessionState.asStateFlow()

    private val _authState =
        MutableStateFlow<AuthState>(AuthState.Authenticated(DEMO_USER))

    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    override suspend fun register(
        email: String,
        password: String,
        currencyCode: String,
    ): RegisterResult {
        delay(SIMULATED_LATENCY_MS)
        return when (email.trim().lowercase()) {
            EMAIL_TAKEN_FIXTURE -> RegisterResult.EmailTaken
            EMAIL_OFFLINE_FIXTURE -> RegisterResult.NetworkError
            else -> RegisterResult.Success
        }
    }

    override suspend fun login(
        email: String,
        password: String,
    ): LoginResult {
        val normalizedEmail = email.trim().lowercase()
        // Network fixture fires before latency so the "Couldn't reach server"
        // path is still interesting — it just never gets further than this.
        if (normalizedEmail == LOGIN_NETWORK_FIXTURE) {
            delay(SIMULATED_LATENCY_MS)
            return LoginResult.NetworkError
        }
        delay(SIMULATED_LATENCY_MS)
        return if (normalizedEmail == LOGIN_VALID_FIXTURE_EMAIL &&
            password == LOGIN_VALID_FIXTURE_PASSWORD
        ) {
            LoginResult.Success
        } else {
            LoginResult.InvalidCredentials
        }
    }

    override suspend fun requestPasswordReset(email: String): PasswordResetResult {
        delay(SIMULATED_LATENCY_MS)
        // Account-enumeration guard: there is deliberately NO "email not
        // found" branch. The server would return 202 either way; this
        // in-memory fixture mirrors that by returning Success for every
        // email except the dedicated offline fixture.
        return when (email.trim().lowercase()) {
            EMAIL_OFFLINE_FIXTURE -> PasswordResetResult.NetworkError
            else -> PasswordResetResult.Success
        }
    }

    /**
     * Clear the local refresh token and flip [sessionState] to SignedOut.
     * The session flip happens AFTER the token clear succeeds so a
     * mid-write crash leaves both representations consistent; on failure
     * neither is mutated.
     *
     * TODO(task_kkibvrbo): When real auth lands, this must clear every per-user
     * singleton cache (Settings / Categories / Expenses). Today the stub fixtures
     * share a single demo@spendly.app row across all four @Singleton repos so the
     * next-user leak is hidden, but as soon as the backend starts returning a real
     * user id per session this becomes a CWE-613 (Insufficient Session Expiration)
     * on multi-user devices. Options: scope the repos to a Hilt UserComponent,
     * expose an explicit `reset()` on each repo and call them here, or restart the
     * process via Process.killProcess(Process.myPid()) on sign-out.
     */
    override suspend fun logout(): LogoutResult {
        delay(SIMULATED_LATENCY_MS)
        return try {
            authTokenStore.clearRefreshToken()
            _sessionState.value = SessionState.SignedOut
            _authState.value = AuthState.Unauthenticated
            LogoutResult.Success
        } catch (@Suppress("TooGenericExceptionCaught") throwable: Throwable) {
            // DataStore wraps IO errors in its own IOException subclass; a
            // broad catch keeps the fallback deterministic without pulling
            // the IO types into the repository boundary. The session flag
            // is NOT flipped — the next retry must observe the authenticated
            // state so the dialog can surface the error inline.
            LogoutResult.NetworkError
        }
    }

    companion object {
        private const val SIMULATED_LATENCY_MS: Long = 400
        internal const val EMAIL_TAKEN_FIXTURE: String = "taken@spendly.test"
        internal const val EMAIL_OFFLINE_FIXTURE: String = "offline@spendly.test"

        internal const val LOGIN_VALID_FIXTURE_EMAIL: String = "valid@spendly.test"
        internal const val LOGIN_VALID_FIXTURE_PASSWORD: String = "password123"
        internal const val LOGIN_NETWORK_FIXTURE: String = "network@fail.test"

        private val DEMO_USER: AuthUser = AuthUser(
            id = "00000000-0000-0000-0000-000000000001",
            email = "demo@spendly.app",
        )
    }
}
