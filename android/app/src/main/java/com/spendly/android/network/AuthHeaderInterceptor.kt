package com.spendly.android.network

import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Adds `Authorization: Bearer <access_token>` to every outbound request when
 * an access token is in memory.
 *
 * Deliberately skips any request that already carries an `Authorization`
 * header (unauthenticated endpoints like `/auth/login` go through a separate
 * refresh OkHttpClient, but tests that mock the chain can force a header too
 * and expect us not to clobber it).
 */
@Singleton
class AuthHeaderInterceptor @Inject constructor(
    private val accessTokenHolder: AccessTokenHolder,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header(HEADER_AUTHORIZATION) != null) {
            return chain.proceed(original)
        }
        val token = accessTokenHolder.value ?: return chain.proceed(original)
        val authenticated: Request = original.newBuilder()
            .header(HEADER_AUTHORIZATION, "Bearer $token")
            .build()
        return chain.proceed(authenticated)
    }

    private companion object {
        const val HEADER_AUTHORIZATION = "Authorization"
    }
}
