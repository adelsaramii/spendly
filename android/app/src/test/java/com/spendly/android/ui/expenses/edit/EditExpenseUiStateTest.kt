package com.spendly.android.ui.expenses.edit

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the `EditExpenseUiState` data class getters (`isDirty`,
 * `isValid`, `canSubmit`). These exercise the view-side guards that keep a
 * double-tap on Save from racing the repository and keep a pristine form
 * from submitting a no-op update — no ViewModel, no coroutines, no repo.
 *
 * The broader VM contract (dispatcher ordering, SharedFlow one-shot events,
 * SavedStateHandle wiring) is covered by `EditExpenseViewModelTest`.
 */
class EditExpenseUiStateTest {

    private val originalSnapshot = EditExpenseUiState.OriginalSnapshot(
        amountCents = 1650L,
        categoryId = "cat_dining",
        dateIso = "2026-11-24",
        note = "Lunch with Priya",
    )

    @Test
    fun `canSubmit is false while a save is in flight`() {
        // Direct snapshot check — exercising the view-side guard that keeps
        // a double-tap on Save from racing the repository.
        val state = EditExpenseUiState(
            mode = EditExpenseScreenMode.Form,
            amountInput = "20.00",
            amountCents = 2000L,
            selectedCategoryId = "cat_dining",
            date = LocalDate.of(2026, 11, 24),
            note = "",
            isSaving = true,
            original = originalSnapshot,
        )
        assertTrue(state.isDirty)
        assertTrue(state.isValid)
        assertFalse(state.canSubmit)
    }

    @Test
    fun `canSubmit stays false for a pristine form`() {
        val state = EditExpenseUiState(
            mode = EditExpenseScreenMode.Form,
            amountInput = "16.50",
            amountCents = 1650L,
            selectedCategoryId = "cat_dining",
            date = LocalDate.of(2026, 11, 24),
            note = "Lunch with Priya",
            original = originalSnapshot,
        )
        assertFalse(state.isDirty)
        assertFalse(state.canSubmit)
    }
}
