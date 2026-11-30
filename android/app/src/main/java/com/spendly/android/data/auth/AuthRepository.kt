package com.spendly.android.data.auth

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Backing field for the default `authState` on [AuthRepository]. Kept
 * top-level so a single immutable [StateFlow] instance is shared across
 * every test stub that falls through to the default implementation —
 * nobody can mutate it (the backing MutableStateFlow is private to this
 * file) and no allocation happens per-stub.
 */
private val AUTH_STATE_UNAUTHENTICATED_BACKING: MutableStateFlow<AuthState> =
    MutableStateFlow(AuthState.Unauthenticated)
private val AUTH_STATE_UNAUTHENTICATED: StateFlow<AuthState> =
    AUTH_STATE_UNAUTHENTICATED_BACKING.asStateFlow()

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
     * Three-state auth lifecycle the navigation guard + splash consume
     * (task_kkibvrbo / ac_e1918733). Separate from [sessionState] because
     * guards also need the explicit `Loading` branch — a cold start may
     * read the DataStore + call `/refresh` before it knows which
     * destination to land on. The in-memory stub exposes only
     * `Authenticated` + `Unauthenticated`; the real Retrofit-backed
     * implementation flips through `Loading` while the refresh probe
     * resolves.
     *
     * Default is `Unauthenticated` so existing ViewModel-level test stubs
     * that only set up `sessionState` keep compiling without boilerplate.
     * Real implementations and the stubs that cover the guard tests
     * override this with their own [StateFlow].
     */
    val authState: StateFlow<AuthState>
        get() = AUTH_STATE_UNAUTHENTICATED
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
