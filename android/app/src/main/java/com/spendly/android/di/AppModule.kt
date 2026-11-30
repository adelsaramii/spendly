package com.spendly.android.di

import android.content.Context
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.AuthTokenStore
import com.spendly.android.data.auth.EncryptedSharedPreferencesAuthTokenStore
import com.spendly.android.network.NetworkAuthRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAuthTokenStore(
        @ApplicationContext context: Context,
    ): AuthTokenStore = EncryptedSharedPreferencesAuthTokenStore(context)
}

/**
 * Binds the real network-backed [AuthRepository] into the Hilt graph.
 * Replaces the InMemory stub that shipped in story_xeb1e5fg — now that
 * the backend /api/v1/auth/{register,login,refresh,logout,forgot-password}
 * endpoints are live (task_kkibvrbo backend
 * slice), every sign-in / register / logout / refresh call goes against
 * the real server.
 *
 * Interface bindings live in a separate `abstract class` module because
 * `@Binds` requires an abstract class, which doesn't mix with the
 * `object`-style provider module above.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AuthBindingsModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        impl: NetworkAuthRepository,
    ): AuthRepository
}
