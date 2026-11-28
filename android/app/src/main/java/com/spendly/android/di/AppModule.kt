package com.spendly.android.di

import android.content.Context
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.AuthTokenStore
import com.spendly.android.data.auth.DataStoreAuthTokenStore
import com.spendly.android.data.auth.InMemoryAuthRepository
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
    ): AuthTokenStore = DataStoreAuthTokenStore(context)
}

/**
 * Interface bindings. Separate from [AppModule] because `@Binds` requires an
 * abstract class / interface, which doesn't mix with an `object` provider.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AuthBindingsModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        impl: InMemoryAuthRepository,
    ): AuthRepository
}
