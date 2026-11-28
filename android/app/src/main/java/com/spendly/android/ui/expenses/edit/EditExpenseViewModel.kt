package com.spendly.android.ui.expenses.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.expenses.CategoryDescriptor
import com.spendly.android.data.expenses.DeleteExpenseResult
import com.spendly.android.data.expenses.Expense
import com.spendly.android.data.expenses.ExpensesRepository
import com.spendly.android.data.expenses.GetExpenseResult
import com.spendly.android.data.expenses.NewExpenseDraft
import com.spendly.android.data.expenses.UpdateExpenseResult
import com.spendly.android.ui.SpendlyRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Inline-validation reasons for the amount field on scr_editexp1. */
enum class EditAmountError { Required, Invalid, NotPositive }

/** Inline-validation reason for the category chip grid on scr_editexp1. */
enum class EditCategoryError { Required }

/**
 * Non-inline error surfaces for the Edit Expense form. Mirrors Add Expense
 * but adds a Delete-specific transient-error variant because the delete
 * flow renders inside the confirm sheet instead of over the form.
 */
enum class EditExpenseGlobalError { SaveNetwork, SaveServer, DeleteNetwork, DeleteServer }

/**
 * Which top-level section the screen is rendering.
 *
 * `Fetching` -> spinner in place of the form (st_editload)
 * `FetchFailed` -> "Couldn't load this expense." empty-state block (st_editerr1 fetch branch)
 * `Form` -> hydrated form (st_editdef1 / st_editvald / st_editerr1 save branch)
 */
sealed interface EditExpenseScreenMode {
    data object Fetching : EditExpenseScreenMode
    data object FetchFailed : EditExpenseScreenMode
    data object Form : EditExpenseScreenMode
}

/**
 * Snapshot of every field + error the Edit Expense screen renders.
 *
 * `canSubmit` mirrors the design spec rule: Save is disabled until the form
 * is dirty AND valid, and stays disabled while a save is in flight. A
 * confirm-delete sheet also disables Save so the two write actions never race.
 */
data class EditExpenseUiState(
    val mode: EditExpenseScreenMode = EditExpenseScreenMode.Fetching,
    val expenseId: String? = null,
    val amountInput: String = "",
    val amountCents: Long? = null,
    val amountError: EditAmountError? = null,
    val selectedCategoryId: String? = null,
    val categoryError: EditCategoryError? = null,
    val date: LocalDate = LocalDate.now(),
    val note: String = "",
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val showConfirmDelete: Boolean = false,
    val globalError: EditExpenseGlobalError? = null,
    val categories: List<CategoryDescriptor> = emptyList(),
    /** Original field snapshot used to compute `isDirty`. Null until fetched. */
    val original: OriginalSnapshot? = null,
) {
    /** Immutable snapshot of the server values to diff against. */
    data class OriginalSnapshot(
        val amountCents: Long,
        val categoryId: String,
        val dateIso: String,
        val note: String?,
    )

    val isValid: Boolean
        get() = amountCents != null && amountCents > 0 && selectedCategoryId != null

    val isDirty: Boolean
        get() {
            val o = original ?: return false
            if (amountCents != o.amountCents) return true
            if (selectedCategoryId != o.categoryId) return true
            if (date.format(DateTimeFormatter.ISO_LOCAL_DATE) != o.dateIso) return true
            val currentNote = note.ifBlank { null }
            if (currentNote != o.note) return true
            return false
        }

    val canSubmit: Boolean
        get() = mode is EditExpenseScreenMode.Form &&
            !isSaving &&
            !isDeleting &&
            !showConfirmDelete &&
            isDirty &&
            isValid
}

/** One-shot navigation signals for scr_editexp1. */
sealed interface EditExpenseEvent {
    /** Expense was saved; host should dismiss and show the "Updated." toast. */
    data object DismissWithSaveSuccess : EditExpenseEvent

    /** Expense was deleted; host should dismiss and show the "Deleted." toast. */
    data object DismissWithDeleteSuccess : EditExpenseEvent

    /** User tapped Close; host should dismiss without a toast. */
    data object DismissCancelled : EditExpenseEvent
}

/**
 * ViewModel for scr_editexp1 (Edit Expense form + delete confirmation).
 *
 *  - StateFlow carries a snapshot [EditExpenseUiState] of every input + error.
 *  - SharedFlow buffers one-shot dismiss events (same precedent as Add Expense).
 *  - The expense id arrives via the Nav route arg `expenseId`. The VM fetches
 *    on init so Paparazzi can snapshot the Fetching state deterministically
 *    by flipping the repo's `GetSeed` before construction.
 *  - `isDirty` guards Save per the AC — users can't save a no-op update.
 */
@HiltViewModel
class EditExpenseViewModel @Inject constructor(
    private val expensesRepository: ExpensesRepository,
    private val clock: Clock,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val expenseId: String = checkNotNull(
        savedStateHandle.get<String>(SpendlyRoutes.EDIT_EXPENSE_ARG_ID),
    ) { "EditExpenseScreen requires an expenseId nav argument." }

    private val _state = MutableStateFlow(
        EditExpenseUiState(
            expenseId = expenseId,
            date = LocalDate.now(clock),
            categories = expensesRepository.categories(),
        ),
    )
    val state: StateFlow<EditExpenseUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<EditExpenseEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<EditExpenseEvent> = _events.asSharedFlow()

    init {
        fetch()
    }

    /** User tapped "Try again" on the fetch-failed state. */
    fun onRetryFetch() {
        if (_state.value.mode !is EditExpenseScreenMode.FetchFailed) return
        fetch()
    }

    private fun fetch() {
        _state.update { it.copy(mode = EditExpenseScreenMode.Fetching, globalError = null) }
        viewModelScope.launch {
            when (val result = expensesRepository.getExpense(expenseId)) {
                is GetExpenseResult.Success -> hydrate(result.expense)
                GetExpenseResult.NotFound,
                GetExpenseResult.NetworkError,
                GetExpenseResult.ServerError,
                -> _state.update { it.copy(mode = EditExpenseScreenMode.FetchFailed) }
            }
        }
    }

    private fun hydrate(expense: Expense) {
        val amountStr = formatAmountMajor(expense.amountCents)
        val date = LocalDate.parse(expense.dateIso)
        _state.update {
            it.copy(
                mode = EditExpenseScreenMode.Form,
                amountInput = amountStr,
                amountCents = expense.amountCents,
                amountError = null,
                selectedCategoryId = expense.categoryId,
                categoryError = null,
                date = date,
                note = expense.note.orEmpty(),
                isSaving = false,
                isDeleting = false,
                showConfirmDelete = false,
                globalError = null,
                original = EditExpenseUiState.OriginalSnapshot(
                    amountCents = expense.amountCents,
                    categoryId = expense.categoryId,
                    dateIso = expense.dateIso,
                    note = expense.note,
                ),
            )
        }
    }

    /** Called on every keystroke. Parses + clears the stale inline error. */
    fun onAmountChanged(raw: String) {
        val parsed = parseAmountCents(raw)
        _state.update {
            it.copy(
                amountInput = raw,
                amountCents = parsed,
                amountError = null,
                globalError = clearSaveGlobalError(it.globalError),
            )
        }
    }

    /** Called on blur from the Amount input. Surfaces the row-level error. */
    fun onAmountBlur() {
        _state.update { it.copy(amountError = validateAmount(it.amountInput)) }
    }

    fun onCategorySelected(id: String) {
        _state.update {
            it.copy(
                selectedCategoryId = id,
                categoryError = null,
                globalError = clearSaveGlobalError(it.globalError),
            )
        }
    }

    fun onDateChanged(date: LocalDate) {
        _state.update { it.copy(date = date) }
    }

    fun onNoteChanged(raw: String) {
        _state.update { it.copy(note = raw) }
    }

    /** Submit the form. Mirrors Add Expense's early-return + guard pattern. */
    fun onSave() {
        val current = _state.value
        if (current.isSaving || current.isDeleting) return
        if (current.mode !is EditExpenseScreenMode.Form) return

        if (!current.isValid) {
            _state.update {
                it.copy(
                    amountError = validateAmount(it.amountInput),
                    categoryError = if (it.selectedCategoryId == null) {
                        EditCategoryError.Required
                    } else {
                        null
                    },
                )
            }
            return
        }
        if (!current.isDirty) return

        val draft = NewExpenseDraft(
            amountCents = current.amountCents!!,
            currencyCode = "USD",
            categoryId = current.selectedCategoryId!!,
            dateIso = current.date.format(DateTimeFormatter.ISO_LOCAL_DATE),
            note = current.note.ifBlank { null },
        )

        _state.update { it.copy(isSaving = true, globalError = null) }

        viewModelScope.launch {
            when (expensesRepository.updateExpense(expenseId, draft)) {
                is UpdateExpenseResult.Success -> {
                    _state.update { it.copy(isSaving = false) }
                    _events.emit(EditExpenseEvent.DismissWithSaveSuccess)
                }
                UpdateExpenseResult.NetworkError -> _state.update {
                    it.copy(isSaving = false, globalError = EditExpenseGlobalError.SaveNetwork)
                }
                UpdateExpenseResult.ServerError -> _state.update {
                    it.copy(isSaving = false, globalError = EditExpenseGlobalError.SaveServer)
                }
            }
        }
    }

    /** Opens the destructive confirmation sheet. */
    fun onDeleteTapped() {
        val current = _state.value
        if (current.isSaving || current.isDeleting) return
        if (current.mode !is EditExpenseScreenMode.Form) return
        _state.update { it.copy(showConfirmDelete = true, globalError = null) }
    }

    /** User chose Cancel inside the confirm sheet. Sheet dismisses. */
    fun onConfirmDeleteCancel() {
        _state.update { it.copy(showConfirmDelete = false) }
    }

    /** User chose Delete inside the confirm sheet. Fires the irreversible delete. */
    fun onConfirmDelete() {
        val current = _state.value
        if (!current.showConfirmDelete) return
        if (current.isDeleting) return
        _state.update { it.copy(isDeleting = true, globalError = null) }
        viewModelScope.launch {
            when (expensesRepository.deleteExpense(expenseId)) {
                DeleteExpenseResult.Success -> {
                    _state.update {
                        it.copy(isDeleting = false, showConfirmDelete = false)
                    }
                    _events.emit(EditExpenseEvent.DismissWithDeleteSuccess)
                }
                DeleteExpenseResult.NetworkError -> _state.update {
                    it.copy(
                        isDeleting = false,
                        showConfirmDelete = false,
                        globalError = EditExpenseGlobalError.DeleteNetwork,
                    )
                }
                DeleteExpenseResult.ServerError -> _state.update {
                    it.copy(
                        isDeleting = false,
                        showConfirmDelete = false,
                        globalError = EditExpenseGlobalError.DeleteServer,
                    )
                }
            }
        }
    }

    fun onClose() {
        _events.tryEmit(EditExpenseEvent.DismissCancelled)
    }

    private fun clearSaveGlobalError(current: EditExpenseGlobalError?): EditExpenseGlobalError? =
        when (current) {
            EditExpenseGlobalError.SaveNetwork,
            EditExpenseGlobalError.SaveServer,
            -> null
            else -> current
        }

    private fun validateAmount(raw: String): EditAmountError? {
        if (raw.isBlank()) return EditAmountError.Required
        val cents = parseAmountCents(raw) ?: return EditAmountError.Invalid
        return if (cents <= 0L) EditAmountError.NotPositive else null
    }

    private fun parseAmountCents(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.matches(AMOUNT_REGEX)) return null
        val dotIdx = trimmed.indexOf('.')
        return if (dotIdx < 0) {
            trimmed.toLongOrNull()?.let { it * 100L }
        } else {
            val whole = trimmed.substring(0, dotIdx).ifEmpty { "0" }
            val frac = trimmed.substring(dotIdx + 1).padEnd(2, '0').take(2)
            val wholeLong = whole.toLongOrNull() ?: return null
            val fracLong = frac.toLongOrNull() ?: return null
            wholeLong * 100L + fracLong
        }
    }

    private fun formatAmountMajor(cents: Long): String {
        val whole = cents / 100
        val frac = (cents % 100).toInt()
        return if (frac == 0) {
            whole.toString()
        } else {
            "%d.%02d".format(whole, frac)
        }
    }

    companion object {
        private val AMOUNT_REGEX = Regex("""^\d+(\.\d{0,2})?$|^\d*\.\d{1,2}$""")
    }
}
