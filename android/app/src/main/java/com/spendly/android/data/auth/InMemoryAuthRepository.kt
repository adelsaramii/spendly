package com.spendly.android.data.auth

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay

/**
 * Stub [AuthRepository] used while the real backend wiring lands.
 *
 * Behaviour is deterministic so Paparazzi and unit tests can exercise every
 * state path without a running server:
 *
 *  - `taken@spendly.test`     → [RegisterResult.EmailTaken]
 *  - `offline@spendly.test`   → [RegisterResult.NetworkError]
 *  - anything else            → [RegisterResult.Success] after a short delay
 *
 * The 400 ms simulated latency is small enough to keep the Register screen
 * responsive on a device, but long enough that the loading state is observable
 * to users and screenshot tests.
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

    companion object {
        private const val SIMULATED_LATENCY_MS: Long = 400
        internal const val EMAIL_TAKEN_FIXTURE: String = "taken@spendly.test"
        internal const val EMAIL_OFFLINE_FIXTURE: String = "offline@spendly.test"
    }
}
