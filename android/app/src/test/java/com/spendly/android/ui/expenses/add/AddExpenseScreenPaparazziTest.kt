package com.spendly.android.ui.expenses.add

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.ui.theme.SpendlyTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_addexpn1 design spec enumerates:
 * Default (empty form), Filled valid, Loading (isSaving), Validation failed,
 * Error (network).
 *
 * Golden images live under `app/src/test/snapshots/images/` and are refreshed
 * by `./gradlew :app:recordPaparazziDebug`. CI runs `verifyPaparazziDebug`.
 */
class AddExpenseScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    // Pin the date so the "Date:" row renders the same across machines.
    private val fixedDate: LocalDate = LocalDate.of(2026, 11, 24)
    private val categories = InMemoryExpensesRepository.ADD_EXPENSE_CATEGORIES

    @Test
    fun addExpense_default_rendersEmptyForm() {
        paparazzi.snapshot {
            SpendlyTheme {
                AddExpenseScreenContent(
                    state = AddExpenseUiState(
                        date = fixedDate,
                        categories = categories,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun addExpense_filledValid_enablesSave() {
        paparazzi.snapshot {
            SpendlyTheme {
                AddExpenseScreenContent(
                    state = AddExpenseUiState(
                        amountInput = "12.50",
                        amountCents = 1250L,
                        selectedCategoryId = "cat_dining",
                        note = "Lunch with Priya",
                        date = fixedDate,
                        categories = categories,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun addExpense_loading_disablesFormAndShowsSpinner() {
        paparazzi.snapshot {
            SpendlyTheme {
                AddExpenseScreenContent(
                    state = AddExpenseUiState(
                        amountInput = "12.50",
                        amountCents = 1250L,
                        selectedCategoryId = "cat_dining",
                        note = "Lunch with Priya",
                        date = fixedDate,
                        isSaving = true,
                        categories = categories,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun addExpense_validationFailed_showsInlineErrors() {
        paparazzi.snapshot {
            SpendlyTheme {
                AddExpenseScreenContent(
                    state = AddExpenseUiState(
                        amountInput = "",
                        amountError = AmountError.Required,
                        categoryError = CategoryError.Required,
                        date = fixedDate,
                        categories = categories,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    autoFocus = false,
                )
            }
        }
    }

    @Test
    fun addExpense_error_showsGlobalErrorBlock() {
        paparazzi.snapshot {
            SpendlyTheme {
                AddExpenseScreenContent(
                    state = AddExpenseUiState(
                        amountInput = "12.50",
                        amountCents = 1250L,
                        selectedCategoryId = "cat_dining",
                        note = "Lunch with Priya",
                        date = fixedDate,
                        globalError = AddExpenseGlobalError.Network,
                        categories = categories,
                    ),
                    onAmountChanged = {}, onAmountBlur = {},
                    onCategorySelected = {}, onDateChanged = {},
                    onNoteChanged = {}, onSave = {}, onClose = {},
                    autoFocus = false,
                )
            }
        }
    }
}
