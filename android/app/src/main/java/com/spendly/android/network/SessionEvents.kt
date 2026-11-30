package com.spendly.android.network

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Process-scoped one-shot channel the [TokenAuthenticator] uses to tell the
 * [com.spendly.android.network.NetworkAuthRepository] that the refresh token
 * is no longer valid.
 *
 * Decoupled from [com.spendly.android.data.auth.AuthRepository] so the
 * authenticator (which lives in `:network`) does not take a direct
 * dependency on the data layer. The repo observes this flow in its
 * constructor and flips its own [com.spendly.android.data.auth.AuthState]
 * to `Unauthenticated`.
 */
@Singleton
class SessionEvents @Inject constructor() {
    private val _invalidations = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    /** Emits each time the backend rejects the current refresh token. */
    val invalidations: SharedFlow<Unit> = _invalidations.asSharedFlow()

    fun emitSessionInvalidated() {
        // tryEmit is fine here — extraBufferCapacity=8 means we never drop
        // an event in practice (OkHttp fires auth failures serially).
        _invalidations.tryEmit(Unit)
    }
}
