package com.spendly.android.data.auth

/**
 * Three-state auth view used by the navigation guard + splash.
 *
 * Split from the terminal [SessionState] because guards need the explicit
 * `Loading` branch — a cold start may read the DataStore + call `/refresh`
 * before it knows which destination to land on. Showing Sign-in before the
 * refresh resolves would flicker the UI on every warm process start.
 *
 * - [Loading] cold-start probe in flight (shows the splash)
 * - [Unauthenticated] no refresh token / refresh returned 401
 * - [Authenticated] refresh succeeded, access token held in memory
 */
sealed interface AuthState {
    data object Loading : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(val user: AuthUser) : AuthState
}

/** Minimal user projection surfaced to UI; mirrors the `User` schema in openapi.yaml. */
data class AuthUser(
    val id: String,
    val email: String,
)
