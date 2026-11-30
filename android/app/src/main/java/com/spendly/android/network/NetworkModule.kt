package com.spendly.android.network

import com.spendly.android.BuildConfig
import com.spendly.android.network.auth.AuthApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Qualifier for the OkHttp client that goes through [TokenAuthenticator]. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AuthenticatedClient

/**
 * Qualifier for the OkHttp client used **only** by [TokenAuthenticator] to
 * perform the refresh call. This client has NO authenticator attached —
 * attaching one here would recurse infinitely on a 401 refresh response.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class RefreshClient

/** Qualifier for the hand-rolled [AuthApi] bound against the un-authenticated client. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class RefreshAuthApi

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val TIMEOUT_SECONDS: Long = 20

    /**
     * Lenient JSON config aligned with kotlinx-serialization defaults in the
     * generated DTOs (`@SerialName` snake_case on the wire, camelCase in
     * Kotlin). `ignoreUnknownKeys` keeps us resilient to server-side
     * additive changes before the next `openApiGenerate`.
     *
     * The generated DTOs mark non-primitive types as `@Contextual`, so every
     * such type needs a serializer registered here or decoding throws at
     * runtime. Today the only one is `java.util.UUID`; a new `format:` in
     * the spec that maps to another contextual type must be added below
     * (NetworkJsonContractTest guards the known ones).
     */
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        serializersModule = SerializersModule {
            contextual(UUID::class, UuidSerializer)
        }
    }

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor =
        HttpLoggingInterceptor().apply {
            // BODY in debug only — release builds strip logging entirely.
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
            else HttpLoggingInterceptor.Level.NONE
        }

    @Provides
    @Singleton
    @RefreshClient
    fun provideRefreshOkHttpClient(
        logging: HttpLoggingInterceptor,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .addInterceptor(logging)
        .build()

    @Provides
    @Singleton
    @AuthenticatedClient
    fun provideAuthenticatedOkHttpClient(
        logging: HttpLoggingInterceptor,
        authHeaderInterceptor: AuthHeaderInterceptor,
        tokenAuthenticator: TokenAuthenticator,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .addInterceptor(authHeaderInterceptor)
        .addInterceptor(logging)
        .authenticator(tokenAuthenticator)
        .build()

    @Provides
    @Singleton
    @RefreshAuthApi
    fun provideRefreshAuthApi(
        @RefreshClient okHttp: OkHttpClient,
        json: Json,
    ): AuthApi = Retrofit.Builder()
        .baseUrl(BuildConfig.BACKEND_BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory(MEDIA_TYPE_JSON.toMediaType()))
        .build()
        .create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideAuthApi(
        @AuthenticatedClient okHttp: OkHttpClient,
        json: Json,
    ): AuthApi = Retrofit.Builder()
        .baseUrl(BuildConfig.BACKEND_BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory(MEDIA_TYPE_JSON.toMediaType()))
        .build()
        .create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideTokenAuthenticator(
        @RefreshAuthApi refreshApiProvider: javax.inject.Provider<AuthApi>,
        tokenStore: com.spendly.android.data.auth.AuthTokenStore,
        accessTokenHolder: AccessTokenHolder,
        sessionEvents: SessionEvents,
    ): TokenAuthenticator = TokenAuthenticator(
        refreshApi = refreshApiProvider,
        tokenStore = tokenStore,
        accessTokenHolder = accessTokenHolder,
        sessionEvents = sessionEvents,
    )

    /**
     * Application-scoped supervisor used by [NetworkAuthRepository] to run
     * its hydrate + session-invalidation collectors. Lives for the process
     * lifetime; cancellation happens implicitly when the JVM exits.
     */
    @Provides
    @Singleton
    @Named("network.applicationScope")
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private const val MEDIA_TYPE_JSON = "application/json"
}
