package com.spendly.android.data.auth

/**
 * Thin auth-boundary the Register / Sign-in flows call into.
 *
 * The real implementation (Retrofit + generated OpenAPI client) ships with the
 * backend register/login endpoints in a follow-up ticket. For now
 * [InMemoryAuthRepository] simulates the outcomes the design spec cares about:
 *  - Register: success, 409 (email taken), network error.
 *  - Login:    success, 401 (invalid credentials), network error.
 */
interface AuthRepository {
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
