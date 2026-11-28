package com.spendly.android.data.auth

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.authDataStore: androidx.datastore.core.DataStore<Preferences>
    by preferencesDataStore(name = "spendly_auth")

/**
 * Minimal auth-token persistence used only to decide the splash → signin/dashboard
 * route. Real token issuance + refresh ships in the sign-in and refresh tickets
 * (task_kkibvrbo, task_whkrcpuz).
 */
interface AuthTokenStore {
    /** Emits whether a refresh token is currently stored. */
    fun hasRefreshToken(): Flow<Boolean>

    /**
     * Clear any stored refresh token so the splash routes to Sign-in on
     * the next cold start. Called by [AuthRepository.logout]; the write
     * is idempotent so logging out twice is a no-op.
     */
    suspend fun clearRefreshToken()
}

/**
 * DataStore-backed implementation of [AuthTokenStore] used for the splash
 * route gate and logout clear. See [AuthTokenStore] for interface contract.
 *
 * TODO(task_kkibvrbo + task_whkrcpuz): This PR never writes an actual refresh
 * token — the store only exposes clear + presence-probe. Before the real
 * `/auth/login` endpoint persists a token here (task_kkibvrbo), swap the
 * backing DataStore for an EncryptedFile-wrapped payload or
 * EncryptedSharedPreferences, so the refresh token is not world-readable in
 * /data/data/com.spendly.android/files/datastore/spendly_auth.preferences_pb
 * on rooted devices (CWE-312 Cleartext Storage of Sensitive Information).
 */
internal class DataStoreAuthTokenStore(
    private val context: Context,
) : AuthTokenStore {

    override fun hasRefreshToken(): Flow<Boolean> =
        context.authDataStore.data.map { prefs ->
            !prefs[REFRESH_TOKEN_KEY].isNullOrBlank()
        }

    override suspend fun clearRefreshToken() {
        context.authDataStore.edit { prefs ->
            prefs.remove(REFRESH_TOKEN_KEY)
        }
    }

    companion object {
        /** Key the sign-in flow will write into; splash only reads presence. */
        val REFRESH_TOKEN_KEY = stringPreferencesKey("refresh_token")
    }
}
