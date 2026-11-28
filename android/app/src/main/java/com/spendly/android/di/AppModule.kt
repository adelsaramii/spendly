package com.spendly.android.di

import android.content.Context
import com.spendly.android.data.auth.AuthTokenStore
import com.spendly.android.data.auth.DataStoreAuthTokenStore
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
