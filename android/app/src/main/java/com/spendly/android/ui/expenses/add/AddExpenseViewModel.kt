package com.spendly.android.ui.expenses.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.expenses.AddExpenseResult
import com.spendly.android.data.expenses.CategoryDescriptor
import com.spendly.android.data.expenses.ExpensesRepository
import com.spendly.android.data.expenses.NewExpenseDraft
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

/** Inline-validation reasons for the amount field on scr_addexpn1. */
enum class AmountError { Required, Invalid, NotPositive }

/** Inline-validation reason for the category chip grid on scr_addexpn1. */
enum class CategoryError { Required }

/**
 * Non-inline error surfaces for the Add Expense form. Matches the
 * "error" state the design spec enumerates — a single inline row inside the
 * sheet rather than a toast.
 */
enum class AddExpenseGlobalError { Network, Server }

/**
 * Snapshot of every field + error the Add Expense screen renders. The
 * `canSubmit` derivative mirrors the design spec rule: Save is disabled
 * until amount parses to a positive value and a category is selected, and
 * also stays disabled while a save is in flight.
 */
data class AddExpenseUiState(
    val amountInput: String = "",
    val amountCents: Long? = null,
    val amountError: AmountError? = null,
    val selectedCategoryId: String? = null,
    val categoryError: CategoryError? = null,
    val date: LocalDate = LocalDate.now(),
    val note: String = "",
    val isSaving: Boolean = false,
    val globalError: AddExpenseGlobalError? = null,
    val categories: List<CategoryDescriptor> = emptyList(),
) {
    val canSubmit: Boolean
        get() = !isSaving &&
            amountCents != null && amountCents > 0 &&
            selectedCategoryId != null
}

/** One-shot navigation signals for scr_addexpn1. */
sealed interface AddExpenseEvent {
    /** Expense was created; host should dismiss and show the "Added." toast. */
    data object DismissWithSuccess : AddExpenseEvent

    /** User tapped Close; host should dismiss without a toast. */
    data object DismissCancelled : AddExpenseEvent
}

/**
 * ViewModel for scr_addexpn1 (Add Expense form).
 *
 *  - StateFlow carries a snapshot [AddExpenseUiState] of every input + error.
 *  - SharedFlow buffers one-shot dismiss events (matches the Dashboard +
 *    Expense List precedent).
 *  - The amount is parsed eagerly on every keystroke so [canSubmit] is
 *    always consistent with what the user sees; however the inline error
 *    for the amount is set on blur or Save only — matching the spec "Save
 *    button disabled while amount missing/<=0 or category missing" rule
 *    without flashing an error on every partial keystroke.
 */
@HiltViewModel
class AddExpenseViewModel @Inject constructor(
    private val expensesRepository: ExpensesRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(
        AddExpenseUiState(
            date = LocalDate.now(clock),
            categories = expensesRepository.categories(),
        ),
    )
    val state: StateFlow<AddExpenseUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<AddExpenseEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<AddExpenseEvent> = _events.asSharedFlow()

    /** Called on every keystroke. Parses + clears the stale inline error. */
    fun onAmountChanged(raw: String) {
        val parsed = parseAmountCents(raw)
        _state.update {
            it.copy(
                amountInput = raw,
                amountCents = parsed,
                amountError = null,
                globalError = null,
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
                globalError = null,
            )
        }
    }

    fun onDateChanged(date: LocalDate) {
        _state.update { it.copy(date = date) }
    }

    fun onNoteChanged(raw: String) {
        _state.update { it.copy(note = raw) }
    }

    /**
     * Submit the form. A double-tap while already saving is silently ignored
     * — the button is also disabled by the view so this only fires if an
     * external caller races it.
     */
    fun onSave() {
        val current = _state.value
        if (current.isSaving) return

        if (!current.canSubmit) {
            _state.update {
                it.copy(
                    amountError = validateAmount(it.amountInput),
                    categoryError = if (it.selectedCategoryId == null) {
                        CategoryError.Required
                    } else {
                        null
                    },
                )
            }
            return
        }

        val draft = NewExpenseDraft(
            amountCents = current.amountCents!!,
            // Currency is not user-pickable on this screen in the MVP spec;
            // backend reads it from the user profile. Hardcode USD for now
            // so the draft is well-formed; real currency lands with the
            // profile endpoint.
            currencyCode = "USD",
            categoryId = current.selectedCategoryId!!,
            dateIso = current.date.format(DateTimeFormatter.ISO_LOCAL_DATE),
            note = current.note.ifBlank { null },
        )

        _state.update { it.copy(isSaving = true, globalError = null) }

        viewModelScope.launch {
            when (expensesRepository.addExpense(draft)) {
                is AddExpenseResult.Success -> {
                    _state.update { it.copy(isSaving = false) }
                    _events.emit(AddExpenseEvent.DismissWithSuccess)
                }
                AddExpenseResult.NetworkError -> _state.update {
                    it.copy(isSaving = false, globalError = AddExpenseGlobalError.Network)
                }
                AddExpenseResult.ServerError -> _state.update {
                    it.copy(isSaving = false, globalError = AddExpenseGlobalError.Server)
                }
            }
        }
    }

    fun onClose() {
        _events.tryEmit(AddExpenseEvent.DismissCancelled)
    }

    /**
     * Collapses blank/invalid/non-positive into the three distinct error
     * reasons the view maps to strings.
     */
    private fun validateAmount(raw: String): AmountError? {
        if (raw.isBlank()) return AmountError.Required
        val cents = parseAmountCents(raw) ?: return AmountError.Invalid
        return if (cents <= 0L) AmountError.NotPositive else null
    }

    /**
     * Parse "12", "12.5", or "12.50" into minor units. Rejects anything with
     * more than two decimal places or non-numeric characters other than a
     * single `.` separator. Returns null on any failure — the caller decides
     * whether to surface Invalid or wait for blur.
     */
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

    companion object {
        // 0 to many digits, optional dot followed by 0 to two digits. Rejects
        // trailing junk and bare "." inputs.
        private val AMOUNT_REGEX = Regex("""^\d+(\.\d{0,2})?$|^\d*\.\d{1,2}$""")
    }
}
