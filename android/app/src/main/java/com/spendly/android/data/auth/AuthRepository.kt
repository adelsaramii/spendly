package com.spendly.android.data.auth

/**
 * Thin auth-boundary the Register / Sign-in flows call into.
 *
 * The real implementation (Retrofit + generated OpenAPI client) ships with the
 * backend register endpoint in a follow-up ticket. For now
 * [InMemoryAuthRepository] simulates the three outcomes the design spec cares
 * about: success → account created, 409 → email already registered, network →
 * transient failure that surfaces as a Toast + retry.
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
