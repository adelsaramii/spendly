package com.spendly.android.data.auth

import kotlinx.coroutines.flow.Flow

/**
 * Thin auth-boundary the Register / Sign-in flows call into.
 *
 * The real implementation (Retrofit + generated OpenAPI client) ships with the
 * backend register/login endpoints in a follow-up ticket. For now
 * [InMemoryAuthRepository] simulates the outcomes the design spec cares about:
 *  - Register: success, 409 (email taken), network error.
 *  - Login:    success, 401 (invalid credentials), network error.
 *  - Logout:   success, network error (best-effort — local session always clears).
 */
interface AuthRepository {

    /**
     * Current session state. Starts in [SessionState.Authenticated] because
     * the only code path reaching Settings today has already passed the
     * splash token probe; the Sign-in / Register flows will flip this
     * once they wire their success paths through the repository. The
     * logout flow transitions this to [SessionState.SignedOut] and is
     * the sole behavioural contract this story
     * (story_xeb1e5fg / ac_d9dc2503) tests.
     */
    val sessionState: Flow<SessionState>
    /**
     * Attempt to register a new account.
     *
     * @param email       trimmed email the user typed
     * @param password    raw password; the repository owns any hashing/transport concerns
     * @param currencyCode ISO 4217 code (e.g. "USD") chosen in the form's Select
     */
    suspend fun register(
        email: String,
        password: String,
        currencyCode: String,
    ): RegisterResult

    /**
     * Attempt to sign in an existing account.
     *
     * @param email    trimmed email the user typed
     * @param password raw password; the repository owns any hashing/transport concerns
     */
    suspend fun login(
        email: String,
        password: String,
    ): LoginResult

    /**
     * Request a password-reset email (scr_forgot01).
     *
     * The server always responds `202 Accepted` regardless of whether the
     * email matches a real account — this is deliberate: branching on a
     * "not found" result would open an account-enumeration side channel.
     * The repository therefore only exposes two outcomes: [PasswordResetResult.Success]
     * (the server accepted the request; the user is told the email is on its
     * way *if* the address is on file) and [PasswordResetResult.NetworkError].
     *
     * @param email trimmed email the user typed
     */
    suspend fun requestPasswordReset(email: String): PasswordResetResult

    /**
     * Sign the user out of the current device session (story_xeb1e5fg).
     *
     *  - Clears the local refresh token so a cold start routes to Sign-in
     *    (ac_d9dc2503).
     *  - Flips [sessionState] to [SessionState.SignedOut].
     *  - Returns [LogoutResult.Success] once the local write completes.
     *    A future network-backed implementation will best-effort hit the
     *    server's revoke endpoint and surface [LogoutResult.NetworkError]
     *    only when the local clear itself fails — the user's UX
     *    expectation ("I tapped Log out and I am logged out") always
     *    wins over a transient server miss.
     */
    suspend fun logout(): LogoutResult
}

/** Outcome of a register attempt as the ViewModel sees it. */
sealed interface RegisterResult {
    /** Account created; caller should route to Dashboard. */
    data object Success : RegisterResult

    /** Server returned 409 — an account with this email already exists. */
    data object EmailTaken : RegisterResult

    /** Could not reach the server (no network, timeout, DNS, 5xx). */
    data object NetworkError : RegisterResult
}

/** Outcome of a login attempt as the ViewModel sees it. */
sealed interface LoginResult {
    /** Credentials valid; caller should route to Dashboard. */
    data object Success : LoginResult

    /** Server returned 401 — the email + password combination is not valid. */
    data object InvalidCredentials : LoginResult

    /** Could not reach the server (no network, timeout, DNS, 5xx). */
    data object NetworkError : LoginResult
}

/**
 * Current authentication state surfaced to feature screens. Only two
 * terminal values today — a richer "refresh in flight" branch will be
 * added when the token-refresh ticket (task_whkrcpuz) lands.
 */
sealed interface SessionState {
    /** A refresh token is held; the user is signed in. */
    data object Authenticated : SessionState

    /** No refresh token; cold starts land on Sign-in. */
    data object SignedOut : SessionState
}

/** Outcome of a logout attempt as the ViewModel sees it. */
sealed interface LogoutResult {
    /**
     * Local session cleared. The ViewModel routes to Sign-in as soon as
     * it observes this. The server-side revoke call (when it exists)
     * is fire-and-forget and must not block this outcome.
     */
    data object Success : LogoutResult

    /**
     * Could not clear the local session (disk full, DataStore corruption,
     * etc). The dialog keeps the destructive button enabled so the user
     * can retry; the UI surfaces a transient error line.
     */
    data object NetworkError : LogoutResult
}

/**
 * Outcome of a password-reset request.
 *
 * NOTE there is intentionally no "email not found" case. The server always
 * returns 202 when it receives a syntactically valid request, so we cannot
 * — and must not — tell the client whether the address was on file. The
 * confirmation copy ("If this email is on file, a reset link is on its
 * way.") is deliberately vague for the same reason.
 */
sealed interface PasswordResetResult {
    /**
     * Server accepted the request (202). Always this for valid requests,
     * regardless of whether the email actually matches an account.
     */
    data object Success : PasswordResetResult

    /** Could not reach the server (no network, timeout, DNS, 5xx). */
    data object NetworkError : PasswordResetResult
}
