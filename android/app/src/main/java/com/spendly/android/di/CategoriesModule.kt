package com.spendly.android.di

import com.spendly.android.data.categories.CategoriesRepository
import com.spendly.android.data.categories.InMemoryCategoriesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for the Categories feature.
 *
 * `InMemoryCategoriesRepository` has a no-arg Kotlin primary constructor
 * with `@Inject` so Hilt can resolve it directly. We use `@Binds` because
 * the class has no default-valued arguments that would force the
 * `@Provides` dance used by `ExpensesModule`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class CategoriesModule {

    @Binds
    @Singleton
    abstract fun bindCategoriesRepository(
        impl: InMemoryCategoriesRepository,
    ): CategoriesRepository
}
