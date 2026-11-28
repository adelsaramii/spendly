package com.spendly.android.di

import com.spendly.android.data.expenses.ExpensesRepository
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

/**
 * Hilt bindings for the Expenses feature.
 *
 * `InMemoryExpensesRepository` has a default-valued Kotlin primary
 * constructor, which Dagger can't see as a single @Inject target (the
 * Kotlin compiler emits both the explicit and the no-arg overload under
 * javac). We provide it explicitly via @Provides instead of @Binds so the
 * default argument stays intact and Hilt still gets its singleton binding.
 *
 * The `provideClock` method lives in the same module so tests that need to
 * control "now" can override it via @TestInstallIn. The clock flows through
 * to [InMemoryExpensesRepository] to pin day-label resolution.
 */
@Module
@InstallIn(SingletonComponent::class)
object ExpensesModule {

    @Provides
    @Singleton
    fun provideExpensesRepository(clock: Clock): ExpensesRepository =
        InMemoryExpensesRepository(clock = clock)

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()
}
