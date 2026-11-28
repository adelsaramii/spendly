package com.spendly.android.data.categories

import com.spendly.android.data.expenses.CategoryHue
import kotlinx.coroutines.flow.StateFlow

/**
 * Category boundary the Categories screen (scr_catlist1) calls into.
 *
 * Replaces the hard-coded `CategoryDescriptor` list that previously lived
 * on `InMemoryExpensesRepository`. The real implementation (Retrofit +
 * generated OpenAPI client + preferences-backed cache) lands with the
 * backend `/categories` endpoints in a follow-up ticket. For now
 * [InMemoryCategoriesRepository] simulates the four terminal states each
 * state in the design spec enumerates so the UI can be built and
 * screenshot-tested end to end without a running server.
 *
 * Built-in categories are deletable + renameable in this MVP — the real
 * server does the same per the design-language open question default.
 */
interface CategoriesRepository {
    /**
     * Current category collection as a hot stream. Collectors receive
     * [CategoriesResult.Loading] first, then the terminal outcome. On
     * [refresh] the flow re-emits [CategoriesResult.Loading] and then the
     * fresh outcome, which mirrors the pull-to-refresh story in
     * `st_catlerr1` ("Check your connection, then pull down to refresh.").
     */
    val categories: StateFlow<CategoriesResult>

    /** Trigger a background refresh. Observers of [categories] see the new result. */
    suspend fun refresh()

    /**
     * Persist a new category. On [AddCategoryResult.Success] the `categories`
     * StateFlow emits a fresh `Data` with the new row appended (hue
     * auto-assigned round-robin).
     */
    suspend fun addCategory(name: String): AddCategoryResult

    /**
     * Rename an existing category. On [RenameCategoryResult.Success] the
     * `categories` StateFlow emits a fresh `Data` with the row updated in
     * place (hue + position preserved).
     */
    suspend fun renameCategory(id: String, name: String): RenameCategoryResult

    /**
     * Permanently remove a category. On [DeleteCategoryResult.Success] the
     * row is dropped from the `categories` StateFlow. Expenses using it
     * keep their amount and date but lose their category — per the design
     * spec's `st_catldel1` body text.
     */
    suspend fun deleteCategory(id: String): DeleteCategoryResult
}

/**
 * One user-visible category. The hue is embedded so the UI can render
 * the row's leading swatch without a secondary lookup.
 *
 * `isBuiltIn` is tracked for display/analytics but does NOT gate edit
 * or delete in MVP (per the design-language open question default). The
 * flag is kept so a future "protect built-ins" toggle has somewhere to
 * live without a migration.
 */
data class Category(
    val id: String,
    val name: String,
    val hue: CategoryHue,
    val isBuiltIn: Boolean = false,
)

/**
 * The four states the Categories screen must render:
 *   - [Loading] -> three skeleton rows (st_catlload)
 *   - [Data]    -> list of rows with the Add footer (st_catldef1 / st_catlemp1 when items is empty)
 *   - [Error]   -> empty-state block with Try again (st_catlerr1)
 *
 * The composable differentiates default vs empty by inspecting `Data.items.isEmpty()`.
 */
sealed interface CategoriesResult {
    data object Loading : CategoriesResult
    data class Data(val items: List<Category>) : CategoriesResult
    data class Error(val reason: String) : CategoriesResult
}

/** Terminal outcomes for [CategoriesRepository.addCategory]. */
sealed interface AddCategoryResult {
    data object Success : AddCategoryResult

    /** A category with the same case-insensitive name already exists. */
    data object DuplicateName : AddCategoryResult

    /** Failed to reach the server (offline, DNS, timeout). */
    data object NetworkError : AddCategoryResult

    /** Server rejected the write (5xx). */
    data object ServerError : AddCategoryResult
}

/** Terminal outcomes for [CategoriesRepository.renameCategory]. */
sealed interface RenameCategoryResult {
    data object Success : RenameCategoryResult
    data object DuplicateName : RenameCategoryResult
    data object NetworkError : RenameCategoryResult
    data object ServerError : RenameCategoryResult
}

/** Terminal outcomes for [CategoriesRepository.deleteCategory]. */
sealed interface DeleteCategoryResult {
    data object Success : DeleteCategoryResult
    data object NetworkError : DeleteCategoryResult
    data object ServerError : DeleteCategoryResult
}
