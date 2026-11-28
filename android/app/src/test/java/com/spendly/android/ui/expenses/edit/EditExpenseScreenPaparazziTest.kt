package com.spendly.android.ui.expenses.edit

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.ui.theme.SpendlyTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_editexp1 design spec enumerates:
 *   - default        (st_editdef1)
 *   - loading        (st_editload)
 *   - validation_failed (st_editvald)
 *   - error_save     (st_editerr1 save-failed branch)
 *   - error_delete   (st_editerr1 delete-failed branch — pins delete copy)
 *   - error_fetch    (st_editerr1 fetch-failed branch)
 *   - confirm_delete (st_editconf)
 *
 * The st_editsucc "success" state is covered by the ViewModel test instead —
 * success triggers a one-shot dismiss event, so there is no steady frame to
 * snapshot.
 *
 * Golden images live under `app/src/test/snapshots/images/` and are refreshed
 * by `./gradlew :app:recordPaparazziDebug`. CI runs `verifyPaparazziDebug`.
 */
class EditExpenseScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    private val fixedDate: LocalDate = LocalDate.of(2026, 11, 24)
    private val categories = InMemoryExpensesRepository.ADD_EXPENSE_CATEGORIES

    private val originalSnapshot = EditExpenseUiState.OriginalSnapshot(
        amountCents = 1650L,
        categoryId = "cat_dining",
        dateIso = "2026-11-24",
        note = "Lunch with Priya",
    )

    private fun baseFormState(): EditExpenseUiState = EditExpenseUiState(
        mode = EditExpenseScreenMode.Form,
        expenseId = "exp_001",
        amountInput = "16.50",
        amountCents = 1650L,
        selectedCategoryId = "cat_dining",
        date = fixedDate,
        note = "Lunch with Priya",
        original = originalSnapshot,
        categories = categories,
    )

    @Test
    fun editExpense_default_rendersPrepopulatedForm() {
        paparazzi.snapshot {
            SpendlyTheme {
                EditExpenseScreenContent(
                    state = baseFormState(),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    onDeleteTapped = {}, onConfirmDeleteCancel = {},
                    onConfirmDelete = {}, onRetryFetch = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun editExpense_loading_showsFetchSpinner() {
        paparazzi.snapshot {
            SpendlyTheme {
                EditExpenseScreenContent(
                    state = EditExpenseUiState(
                        mode = EditExpenseScreenMode.Fetching,
                        expenseId = "exp_001",
                        categories = categories,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    onDeleteTapped = {}, onConfirmDeleteCancel = {},
                    onConfirmDelete = {}, onRetryFetch = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun editExpense_validationFailed_showsInlineErrors() {
        paparazzi.snapshot {
            SpendlyTheme {
                EditExpenseScreenContent(
                    state = baseFormState().copy(
                        amountInput = "",
                        amountCents = null,
                        amountError = EditAmountError.Required,
                        selectedCategoryId = null,
                        categoryError = EditCategoryError.Required,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    onDeleteTapped = {}, onConfirmDeleteCancel = {},
                    onConfirmDelete = {}, onRetryFetch = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun editExpense_errorSave_showsGlobalErrorBanner() {
        paparazzi.snapshot {
            SpendlyTheme {
                EditExpenseScreenContent(
                    state = baseFormState().copy(
                        globalError = EditExpenseGlobalError.SaveNetwork,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    onDeleteTapped = {}, onConfirmDeleteCancel = {},
                    onConfirmDelete = {}, onRetryFetch = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun editExpense_errorDelete_showsGlobalErrorBanner() {
        // Pins the delete-copy variant of the global error banner so a
        // regression in GlobalErrorBlock's `when` mapping (which previously
        // showed save-flow copy for delete failures) would fail verify.
        paparazzi.snapshot {
            SpendlyTheme {
                EditExpenseScreenContent(
                    state = baseFormState().copy(
                        globalError = EditExpenseGlobalError.DeleteNetwork,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    onDeleteTapped = {}, onConfirmDeleteCancel = {},
                    onConfirmDelete = {}, onRetryFetch = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun editExpense_errorFetch_showsRetryBlock() {
        paparazzi.snapshot {
            SpendlyTheme {
                EditExpenseScreenContent(
                    state = EditExpenseUiState(
                        mode = EditExpenseScreenMode.FetchFailed,
                        expenseId = "exp_001",
                        categories = categories,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    onDeleteTapped = {}, onConfirmDeleteCancel = {},
                    onConfirmDelete = {}, onRetryFetch = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun editExpense_confirmDelete_showsDialogOverForm() {
        paparazzi.snapshot {
            SpendlyTheme {
                EditExpenseScreenContent(
                    state = baseFormState().copy(showConfirmDelete = true),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    onDeleteTapped = {}, onConfirmDeleteCancel = {},
                    onConfirmDelete = {}, onRetryFetch = {},
                    autoFocus = false,
                )
            }
        }
    }
}
