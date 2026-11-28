package com.spendly.android.data.settings

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stub [SettingsRepository] used while the real `/me/preferences` endpoint
 * lands.
 *
 * Behaviour is deterministic so Paparazzi + unit tests exercise every
 * branch without a running server. The default seed yields the fixture
 * [DEFAULT_PREFERENCES] after a short simulated latency. The `errorSeed`
 * field flips the next refresh terminal to [SettingsResult.Error].
 *
 * A separate [CoroutineScope] is created so the initial fetch kicked off
 * from `init` doesn't leak into whatever scope the consumer is collecting
 * from — the ViewModel's `viewModelScope` observes the resulting
 * [StateFlow], it does not drive the fetch itself. Unit tests swap the
 * injected scope via [InMemorySettingsRepository] constructor so the
 * test dispatcher controls time (via `advanceTimeBy`).
 */
@Singleton
class InMemorySettingsRepository @Inject constructor() : SettingsRepository {

    private val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _preferences: MutableStateFlow<SettingsResult> =
        MutableStateFlow(SettingsResult.Loading)

    override val preferences: StateFlow<SettingsResult> = _preferences.asStateFlow()

    /**
     * Test helper: flips the next [refresh] terminal to
     * [SettingsResult.Error] (or back to a success if `null`). Public so
     * the ViewModel test + Paparazzi harness can walk the error branch
     * without a new in-memory subclass.
     */
    var errorSeed: SettingsResult.ErrorReason? = null

    init {
        // Kick off the initial hydrating fetch on construction. We honour the
        // simulated latency so the st_settload skeleton is a reachable state
        // during real-device smoke tests; unit + Paparazzi tests inject their
        // own scope / dispatcher so this block never races their setUp.
        scope.launch { fetch() }
    }

    override suspend fun refresh() {
        _preferences.update { SettingsResult.Loading }
        fetch()
    }

    private suspend fun fetch() {
        delay(SIMULATED_LATENCY_MS)
        _preferences.update {
            when (val reason = errorSeed) {
                null -> SettingsResult.Data(DEFAULT_PREFERENCES)
                else -> SettingsResult.Error(reason)
            }
        }
    }

    companion object {
        /**
         * Simulated server latency. 300 ms matches the design spec's
         * st_settload state: short enough to feel responsive on a device
         * yet long enough that the skeleton frame is observable to users
         * and Paparazzi.
         */
        internal const val SIMULATED_LATENCY_MS: Long = 300L

        /**
         * Default fixture emitted on a successful refresh. The email is a
         * fixture value matching the sign-in / register fixtures so the
         * screen renders consistently across smoke tests.
         */
        val DEFAULT_PREFERENCES: UserPreferences = UserPreferences(
            email = "demo@spendly.app",
            currencyCode = "USD",
            appVersion = "1.0.0",
        )
    }
}
