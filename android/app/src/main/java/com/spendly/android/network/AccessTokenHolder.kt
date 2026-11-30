package com.spendly.android.network

import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-scoped holder for the current access token.
 *
 * Access tokens are 15-minute JWTs (HS256) issued by `/api/v1/auth/login` and
 * `/api/v1/auth/refresh`. We deliberately never persist them — they live only
 * in this [AtomicReference] for the lifetime of the process. On cold start the
 * token is null; [com.spendly.android.network.NetworkAuthRepository] hydrates it
 * by exchanging the on-disk refresh token.
 *
 * Shared between [AuthHeaderInterceptor] (which reads for every outbound
 * request) and [TokenAuthenticator] (which writes after a refresh). Using an
 * atomic reference keeps the read path lock-free while the authenticator can
 * CAS the new value in from its synchronized block.
 */
@Singleton
class AccessTokenHolder @Inject constructor() {
    private val current = AtomicReference<String?>(null)

    val value: String? get() = current.get()

    fun set(token: String?) {
        current.set(token)
    }

    fun clear() {
        current.set(null)
    }
}
