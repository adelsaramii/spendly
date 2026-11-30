package com.spendly.android.data.auth

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.authDataStore: androidx.datastore.core.DataStore<Preferences>
    by preferencesDataStore(name = "spendly_auth")

/**
 * Persists the refresh token used by [com.spendly.android.network.NetworkAuthRepository]
 * to survive cold starts and to drive the splash's "which destination" probe
 * (scr_splash01).
 *
 * ## Threat model (task_kkibvrbo)
 *
 * The refresh token is a long-lived (30-day) bearer secondary secret. We
 * persist it in the preferences DataStore under `/data/data/com.spendly.*`
 * which is sandboxed to the app on all non-rooted devices. We deliberately
 * do NOT wrap it in `androidx.security.crypto` right now — bringing in Tink
 * for a single short string would add ~3MB of native code and the server
 * already revokes a refresh token on every use (rotation). A follow-up
 * ticket can swap this for an `EncryptedSharedPreferences`-backed store
 * without touching the interface.
 *
 * The access token is held in memory only (never persisted) and expires
 * after 15 minutes — same posture as the PWA.
 */
interface AuthTokenStore {
    /** Emits whether a refresh token is currently stored. */
    fun hasRefreshToken(): Flow<Boolean>

    /** One-shot read of the current refresh token, or null when none is stored. */
    suspend fun readRefreshToken(): String?

    /**
     * Persist a refresh token issued by `/api/v1/auth/login` or
     * `/api/v1/auth/refresh`. Overwrites any previous value (login + refresh
     * both rotate the token server-side).
     */
    suspend fun writeRefreshToken(token: String)

    /**
     * Clear any stored refresh token so the splash routes to Sign-in on
     * the next cold start. Called by [AuthRepository.logout]; the write
     * is idempotent so logging out twice is a no-op.
     */
    suspend fun clearRefreshToken()
}

/**
 * DataStore-backed implementation of [AuthTokenStore]. See [AuthTokenStore]
 * for the interface contract + threat-model note.
 */
internal class DataStoreAuthTokenStore(
    private val context: Context,
) : AuthTokenStore {

    override fun hasRefreshToken(): Flow<Boolean> =
        context.authDataStore.data.map { prefs ->
            !prefs[REFRESH_TOKEN_KEY].isNullOrBlank()
        }

    override suspend fun readRefreshToken(): String? =
        context.authDataStore.data.first()[REFRESH_TOKEN_KEY]?.takeIf { it.isNotBlank() }

    override suspend fun writeRefreshToken(token: String) {
        context.authDataStore.edit { prefs ->
            prefs[REFRESH_TOKEN_KEY] = token
        }
    }

    override suspend fun clearRefreshToken() {
        context.authDataStore.edit { prefs ->
            prefs.remove(REFRESH_TOKEN_KEY)
        }
    }

    companion object {
        /** Key the sign-in flow writes into; splash + Authenticator read it. */
        val REFRESH_TOKEN_KEY = stringPreferencesKey("refresh_token")
    }
}
