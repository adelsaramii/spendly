package com.spendly.android.ui.categories

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.data.categories.Category
import com.spendly.android.data.expenses.CategoryHue
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_catlist1 design spec enumerates:
 *
 *   - categories_default_rendersSixBuiltIns     (st_catldef1)
 *   - categories_loading_showsThreeSkeletons    (st_catlload)
 *   - categories_empty_showsAddPrompt           (st_catlemp1)
 *   - categories_error_showsRetry               (st_catlerr1)
 *   - categories_addDialog_showsEmptyInputState (st_catladd1)
 *   - categories_renameDialog_showsPrefilled    (st_catlren1)
 *   - categories_deleteDialog_showsDestructiveConfirm (st_catldel1)
 *
 * Golden images live under `app/src/test/snapshots/images/` and are
 * refreshed by `./gradlew :app:recordPaparazziDebug`. CI runs
 * `verifyPaparazziDebug`.
 */
class CategoriesScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    private val sixBuiltIns: List<Category> = listOf(
        Category("cat_housing", "Housing", CategoryHue.Clay, isBuiltIn = true),
        Category("cat_groceries", "Groceries", CategoryHue.Moss, isBuiltIn = true),
        Category("cat_dining", "Dining out", CategoryHue.Rose, isBuiltIn = true),
        Category("cat_transport", "Transport", CategoryHue.Slate, isBuiltIn = true),
        Category("cat_subs", "Subscriptions", CategoryHue.Olive, isBuiltIn = true),
        Category("cat_misc", "Misc", CategoryHue.Ochre, isBuiltIn = true),
    )

    private fun defaultState(): CategoriesUiState = CategoriesUiState(
        mode = CategoriesMode.Data(sixBuiltIns),
    )

    private fun render(state: CategoriesUiState, onBack: (() -> Unit)? = {}) {
        paparazzi.snapshot {
            SpendlyTheme {
                CategoriesContent(
                    state = state,
                    onAddTap = {},
                    onRenameTap = {},
                    onDeleteTap = {},
                    onDraftChange = {},
                    onDismiss = {},
                    onConfirmAdd = {},
                    onConfirmRename = {},
                    onConfirmDelete = {},
                    onRetry = {},
                    onBack = onBack,
                )
            }
        }
    }

    @Test
    fun categories_default_rendersSixBuiltIns() {
        render(defaultState())
    }

    /**
     * Shell-mode variant: when CategoriesScreen is the bottom-nav tab
     * destination (not pushed from Settings), `onBack` is null so the
     * top-bar back arrow is omitted. Sibling tabs (Dashboard / Expenses /
     * Settings) share this bare-top-bar treatment.
     */
    @Test
    fun categories_default_rendersWithoutBackArrow() {
        render(defaultState(), onBack = null)
    }

    @Test
    fun categories_loading_showsThreeSkeletons() {
        render(CategoriesUiState(mode = CategoriesMode.Loading))
    }

    @Test
    fun categories_empty_showsAddPrompt() {
        render(CategoriesUiState(mode = CategoriesMode.Empty))
    }

    @Test
    fun categories_error_showsRetry() {
        render(CategoriesUiState(mode = CategoriesMode.Error("network")))
    }

    @Test
    fun categories_addDialog_showsEmptyInputState() {
        render(
            defaultState().copy(
                pendingDialog = CategoryDialog.Add(draftName = "", error = null),
            ),
        )
    }

    @Test
    fun categories_renameDialog_showsPrefilled() {
        render(
            defaultState().copy(
                pendingDialog = CategoryDialog.Rename(
                    categoryId = "cat_groceries",
                    categoryOriginalName = "Groceries",
                    draftName = "Groceries",
                ),
            ),
        )
    }

    @Test
    fun categories_deleteDialog_showsDestructiveConfirm() {
        render(
            defaultState().copy(
                pendingDialog = CategoryDialog.Delete(
                    categoryId = "cat_dining",
                    categoryName = "Dining out",
                ),
            ),
        )
    }
}
