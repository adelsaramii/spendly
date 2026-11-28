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
