package com.spendly.android.data.auth

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay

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
 * The 400 ms simulated latency is small enough to keep the Register / Sign-in
 * screens responsive on a device, but long enough that the loading state is
 * observable to users and screenshot tests.
 */
@Singleton
class InMemoryAuthRepository @Inject constructor() : AuthRepository {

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

    companion object {
        private const val SIMULATED_LATENCY_MS: Long = 400
        internal const val EMAIL_TAKEN_FIXTURE: String = "taken@spendly.test"
        internal const val EMAIL_OFFLINE_FIXTURE: String = "offline@spendly.test"

        internal const val LOGIN_VALID_FIXTURE_EMAIL: String = "valid@spendly.test"
        internal const val LOGIN_VALID_FIXTURE_PASSWORD: String = "password123"
        internal const val LOGIN_NETWORK_FIXTURE: String = "network@fail.test"
    }
}
