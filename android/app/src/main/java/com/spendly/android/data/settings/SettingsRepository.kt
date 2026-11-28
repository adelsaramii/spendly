package com.spendly.android.data.settings

import kotlinx.coroutines.flow.StateFlow

/**
 * User-preference boundary the Settings screen (scr_settng01) calls into.
 *
 * The real implementation (Retrofit + generated OpenAPI client + a
 * preferences-backed cache) lands with the backend `/me/preferences`
 * endpoint in a follow-up ticket (story_f5ciyw89). For now
 * [InMemorySettingsRepository] simulates the three terminal states each
 * state in the design spec enumerates so the UI can be built and
 * screenshot-tested end to end without a running server.
 */
interface SettingsRepository {
    /**
     * Current user preferences as a hot stream. Collectors receive
     * [SettingsResult.Loading] first, then the terminal outcome. On
     * [refresh] the flow re-emits [SettingsResult.Loading] and then the
     * fresh outcome, which mirrors the pull-to-refresh story in
     * `st_setterr1` ("Pull down to refresh.").
     */
    val preferences: StateFlow<SettingsResult>

    /** Trigger a background refresh. Observers of [preferences] see the new result. */
    suspend fun refresh()
}

/**
 * The three states the Settings screen must render without any extra
 * tri-state booleans in the ViewModel:
 *   - [Loading] -> skeleton glyphs (st_settload)
 *   - [Data]    -> hydrated identity header + rows (st_settdef1)
 *   - [Error]   -> toast + "—" placeholder trailing values (st_setterr1)
 */
sealed interface SettingsResult {
    data object Loading : SettingsResult
    data class Data(val preferences: UserPreferences) : SettingsResult
    data class Error(val reason: ErrorReason) : SettingsResult

    /**
     * Fault class carried on [Error]. `Network` is the one `st_setterr1`
     * exposes to the user; `Server` is modeled too so the real Retrofit
     * repo can distinguish without the ViewModel branching on an HTTP
     * status code.
     */
    enum class ErrorReason { Network, Server }
}

/**
 * Snapshot of the identity + preference values the Settings screen
 * renders. The repository owns the shape; the ViewModel only maps it
 * into row-level view data.
 */
data class UserPreferences(
    val email: String,
    val currencyCode: String,
    val appVersion: String,
)
