package com.spendly.android.data.categories

import androidx.annotation.VisibleForTesting
import com.spendly.android.data.expenses.CategoryHue
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stub [CategoriesRepository] used while the real `/categories` endpoints
 * land.
 *
 * Behaviour is deterministic so Paparazzi + unit tests exercise every
 * branch without a running server. The default seed yields the six
 * built-in categories matching the existing palette after a short
 * simulated latency. `errorSeed` flips the next refresh terminal to
 * [CategoriesResult.Error]. `addErrorSeed`, `renameErrorSeed`, and
 * `deleteErrorSeed` flip the next write to the configured failure so the
 * dialog error branches are exercisable end-to-end.
 *
 * Mirrors [com.spendly.android.data.settings.InMemorySettingsRepository]'s
 * scope + latency pattern so the authenticated-app stubs remain consistent.
 */
@Singleton
class InMemoryCategoriesRepository @Inject constructor() : CategoriesRepository {

    private val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _categories: MutableStateFlow<CategoriesResult> =
        MutableStateFlow(CategoriesResult.Loading)

    override val categories: StateFlow<CategoriesResult> = _categories.asStateFlow()

    /**
     * Test helper: flips the next [refresh] terminal to
     * [CategoriesResult.Error] (or back to a success if `null`). Public so
     * the ViewModel test + Paparazzi harness can walk the error branch
     * without a new in-memory subclass.
     */
    @VisibleForTesting
    var errorSeed: String? = null

    /** Test helper: flips the next [addCategory] call to the configured failure. */
    @VisibleForTesting
    var addErrorSeed: AddCategoryResult? = null

    /** Test helper: flips the next [renameCategory] call to the configured failure. */
    @VisibleForTesting
    var renameErrorSeed: RenameCategoryResult? = null

    /** Test helper: flips the next [deleteCategory] call to the configured failure. */
    @VisibleForTesting
    var deleteErrorSeed: DeleteCategoryResult? = null

    /**
     * Mutable snapshot of the current categories. The StateFlow emits a
     * copy of this list on every write, which keeps the public contract
     * immutable while letting the stub mutate in place.
     */
    private val items: MutableList<Category> = DEFAULT_CATEGORIES.toMutableList()

    /**
     * Round-robin counter used to pick the next hue for a new category.
     * Bumped on every successful add so a fresh category gets the next
     * swatch in [PALETTE] order. Wraps on overflow.
     */
    private var hueCursor: Int = DEFAULT_CATEGORIES.size

    init {
        // Kick off the initial hydrating fetch on construction. We honour
        // the simulated latency so the st_catlload skeleton is a
        // reachable state during real-device smoke tests; unit + Paparazzi
        // tests inject their own scope / dispatcher so this block never
        // races their setUp.
        scope.launch { fetch() }
    }

    override suspend fun refresh() {
        _categories.update { CategoriesResult.Loading }
        fetch()
    }

    override suspend fun addCategory(name: String): AddCategoryResult {
        val trimmed = name.trim()
        when (val seed = addErrorSeed) {
            null -> Unit
            else -> {
                delay(SIMULATED_WRITE_LATENCY_MS)
                return seed
            }
        }
        if (isDuplicate(trimmed, excludeId = null)) {
            delay(SIMULATED_WRITE_LATENCY_MS)
            return AddCategoryResult.DuplicateName
        }
        delay(SIMULATED_WRITE_LATENCY_MS)

        val hue = PALETTE[hueCursor.mod(PALETTE.size)]
        hueCursor += 1
        // Use a UUID suffix so add -> delete -> add within the same
        // session can never recycle an id (the real server mints ids,
        // this stub mimics that uniqueness contract). `hueCursor` is
        // kept strictly for palette rotation.
        val newCategory = Category(
            id = "cat_new_" + UUID.randomUUID().toString().take(8),
            name = trimmed,
            hue = hue,
            isBuiltIn = false,
        )
        items.add(newCategory)
        _categories.update { CategoriesResult.Data(items.toList()) }
        return AddCategoryResult.Success
    }

    override suspend fun renameCategory(id: String, name: String): RenameCategoryResult {
        val trimmed = name.trim()
        when (val seed = renameErrorSeed) {
            null -> Unit
            else -> {
                delay(SIMULATED_WRITE_LATENCY_MS)
                return seed
            }
        }
        if (isDuplicate(trimmed, excludeId = id)) {
            delay(SIMULATED_WRITE_LATENCY_MS)
            return RenameCategoryResult.DuplicateName
        }
        delay(SIMULATED_WRITE_LATENCY_MS)

        val index = items.indexOfFirst { it.id == id }
        if (index == -1) return RenameCategoryResult.ServerError
        items[index] = items[index].copy(name = trimmed)
        _categories.update { CategoriesResult.Data(items.toList()) }
        return RenameCategoryResult.Success
    }

    override suspend fun deleteCategory(id: String): DeleteCategoryResult {
        when (val seed = deleteErrorSeed) {
            null -> Unit
            else -> {
                delay(SIMULATED_WRITE_LATENCY_MS)
                return seed
            }
        }
        delay(SIMULATED_WRITE_LATENCY_MS)

        val removed = items.removeAll { it.id == id }
        if (!removed) return DeleteCategoryResult.ServerError
        _categories.update { CategoriesResult.Data(items.toList()) }
        return DeleteCategoryResult.Success
    }

    private fun isDuplicate(name: String, excludeId: String?): Boolean =
        items.any { it.id != excludeId && it.name.equals(name, ignoreCase = true) }

    private suspend fun fetch() {
        delay(SIMULATED_LATENCY_MS)
        _categories.update {
            when (val reason = errorSeed) {
                null -> CategoriesResult.Data(items.toList())
                else -> CategoriesResult.Error(reason)
            }
        }
    }

    companion object {
        /**
         * Simulated server latency. 300 ms matches the design spec's
         * st_catlload state: short enough to feel responsive on a device
         * yet long enough that the skeleton frame is observable to users
         * and Paparazzi.
         */
        internal const val SIMULATED_LATENCY_MS: Long = 300L

        /**
         * Simulated write latency for add/rename/delete. 200 ms is
         * deliberately shorter than the hydrating fetch so the dialog
         * dismisses quickly on commit.
         */
        internal const val SIMULATED_WRITE_LATENCY_MS: Long = 200L

        /**
         * Hue palette used to round-robin-assign swatches to new
         * categories. Order matches the six seeded built-ins' hues so a
         * fresh category always picks the next swatch in the rotation.
         */
        val PALETTE: List<CategoryHue> = listOf(
            CategoryHue.Clay,
            CategoryHue.Moss,
            CategoryHue.Rose,
            CategoryHue.Slate,
            CategoryHue.Olive,
            CategoryHue.Ochre,
        )

        /**
         * Six seeded built-in categories. Matches the fixture used by the
         * Dashboard / Expense List / Add Expense screens so the three
         * surfaces share one color story.
         */
        val DEFAULT_CATEGORIES: List<Category> = listOf(
            Category("cat_housing", "Housing", CategoryHue.Clay, isBuiltIn = true),
            Category("cat_groceries", "Groceries", CategoryHue.Moss, isBuiltIn = true),
            Category("cat_dining", "Dining out", CategoryHue.Rose, isBuiltIn = true),
            Category("cat_transport", "Transport", CategoryHue.Slate, isBuiltIn = true),
            Category("cat_subs", "Subscriptions", CategoryHue.Olive, isBuiltIn = true),
            Category("cat_misc", "Misc", CategoryHue.Ochre, isBuiltIn = true),
        )
    }
}
