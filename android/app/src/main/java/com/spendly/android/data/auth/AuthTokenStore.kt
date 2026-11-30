package com.spendly.android.data.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Persists the refresh token used by [com.spendly.android.network.NetworkAuthRepository]
 * to survive cold starts and to drive the splash's "which destination" probe
 * (scr_splash01).
 *
 * ## Threat model (task_kkibvrbo, hardened post-review)
 *
 * The refresh token is a long-lived (30-day) bearer secondary secret. It is
 * persisted via [EncryptedSharedPreferences] with an AES-GCM scheme, keyed
 * by a [MasterKey] rooted in the Android Keystore. On a device with a secure
 * element, the master key never leaves the TEE; on devices without one, it is
 * still protected from arbitrary app-local file reads by the keystore's
 * access controls.
 *
 * Combined with `android:allowBackup="false"` and the `datastore/` /
 * `shared_prefs/` exclusions in `backup_rules.xml` / `data_extraction_rules.xml`,
 * this covers:
 *   - rooted-device / `adb backup` file exfil (encrypted at rest)
 *   - path-traversal / exported-provider leaks (encrypted at rest)
 *   - Android auto-backup to Google Drive (excluded by rules + allowBackup=false)
 *
 * The access token is held in memory only (never persisted) and expires after
 * 15 minutes — same posture as the PWA.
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
 * [EncryptedSharedPreferences]-backed implementation of [AuthTokenStore].
 * See [AuthTokenStore] for the interface contract + threat-model note.
 *
 * SharedPreferences I/O is blocking, so every suspend method hops onto
 * [Dispatchers.IO]. A [MutableStateFlow] mirrors the "has a token" bit so
 * UI consumers (SplashViewModel) can observe presence reactively without
 * reading the file on each tick.
 */
internal class EncryptedSharedPreferencesAuthTokenStore(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AuthTokenStore {

    private val preferences: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context.applicationContext, MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private val hasToken = MutableStateFlow(readRefreshTokenBlocking() != null)

    override fun hasRefreshToken(): Flow<Boolean> = hasToken.asStateFlow()

    override suspend fun readRefreshToken(): String? = withContext(ioDispatcher) {
        readRefreshTokenBlocking()
    }

    override suspend fun writeRefreshToken(token: String) = withContext(ioDispatcher) {
        preferences.edit().putString(REFRESH_TOKEN_KEY, token).apply()
        hasToken.value = token.isNotBlank()
    }

    override suspend fun clearRefreshToken() = withContext(ioDispatcher) {
        preferences.edit().remove(REFRESH_TOKEN_KEY).apply()
        hasToken.value = false
    }

    private fun readRefreshTokenBlocking(): String? =
        preferences.getString(REFRESH_TOKEN_KEY, null)?.takeIf { it.isNotBlank() }

    companion object {
        /** File name under `/data/data/<pkg>/shared_prefs/`. */
        const val PREFS_FILE = "spendly_auth_secure"

        /** Key the sign-in flow writes into; splash + Authenticator read it. */
        const val REFRESH_TOKEN_KEY = "refresh_token"
    }
}
