package com.spendly.android.di

import com.spendly.android.data.currency.CurrencyRepository
import com.spendly.android.data.currency.InMemoryCurrencyRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for the Currency picker (scr_crncy001).
 *
 * `InMemoryCurrencyRepository` has a no-arg constructor so `@Binds` is a
 * clean match. Swapping to a backend-driven implementation (e.g. one
 * that fetches `/currencies`) later lands by replacing this `@Binds`
 * target — the picker ViewModel keeps the [CurrencyRepository]
 * interface dependency and the swap is invisible to the UI layer.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class CurrencyBindingsModule {

    @Binds
    @Singleton
    abstract fun bindCurrencyRepository(
        impl: InMemoryCurrencyRepository,
    ): CurrencyRepository
}
