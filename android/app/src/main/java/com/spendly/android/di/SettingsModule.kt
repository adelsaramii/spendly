package com.spendly.android.di

import com.spendly.android.data.settings.InMemorySettingsRepository
import com.spendly.android.data.settings.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for the Settings feature.
 *
 * `InMemorySettingsRepository` has a no-arg constructor so `@Binds` is a
 * clean match (no `@Provides` indirection like `ExpensesModule` needs).
 * Swapping to the real Retrofit-backed implementation happens by
 * replacing this `@Binds` target — the ViewModel keeps the
 * [SettingsRepository] interface dependency and the swap is invisible
 * to the UI layer.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsBindingsModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        impl: InMemorySettingsRepository,
    ): SettingsRepository
}
