package com.spendly.android.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.categories.AddCategoryResult
import com.spendly.android.data.categories.CategoriesRepository
import com.spendly.android.data.categories.CategoriesResult
import com.spendly.android.data.categories.Category
import com.spendly.android.data.categories.DeleteCategoryResult
import com.spendly.android.data.categories.RenameCategoryResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Inline-validation reason for the category name field. One enum covers
 * both the Add and Rename dialogs; the composable maps each value to a
 * string resource.
 */
enum class CategoryNameError { Required, Duplicate }

/**
 * Non-inline error surfaces for the Categories screen. These render as
 * a transient toast/snackbar under the list, not inside the dialog, so
 * users can still see which row they were operating on.
 */
enum class CategoryTransientError {
    AddNetwork, AddServer,
    RenameNetwork, RenameServer,
    DeleteNetwork, DeleteServer,
}

/**
 * Which top-level mode the screen is rendering. Maps 1:1 onto the four
 * non-dialog states in the design spec (st_catlload / st_catldef1 /
 * st_catlemp1 / st_catlerr1).
 */
sealed interface CategoriesMode {
    data object Loading : CategoriesMode
    data class Data(val items: List<Category>) : CategoriesMode
    data object Empty : CategoriesMode
    data class Error(val reason: String) : CategoriesMode
}

/**
 * The three dialog variants the screen can superimpose on the list.
 *
 *  - [Add]    -> empty text field + Add button (st_catladd1)
 *  - [Rename] -> prefilled text field + Save button (st_catlren1)
 *  - [Delete] -> destructive confirmation sheet (st_catldel1)
 *
 * Only one dialog is ever open at a time. Null means no dialog is open.
 */
sealed interface CategoryDialog {
    data class Add(
        val draftName: String = "",
        val error: CategoryNameError? = null,
    ) : CategoryDialog

    data class Rename(
        val categoryId: String,
        val categoryOriginalName: String,
        val draftName: String,
        val error: CategoryNameError? = null,
    ) : CategoryDialog

    data class Delete(
        val categoryId: String,
        val categoryName: String,
    ) : CategoryDialog
}

/**
 * Snapshot of every field the Categories screen renders. Pure-data so
 * the stateless `CategoriesContent` composable can be driven directly
 * from Paparazzi fixtures without materializing a ViewModel.
 */
data class CategoriesUiState(
    val mode: CategoriesMode = CategoriesMode.Loading,
    val pendingDialog: CategoryDialog? = null,
    /**
     * `true` while an add/rename/delete call is in flight. Guards the
     * dialog's primary button against double-submits.
     */
    val inFlight: Boolean = false,
    /** Non-inline error carried after a dialog closes on write failure. */
    val transientError: CategoryTransientError? = null,
)

/** One-shot navigation signals from the Categories screen. */
sealed interface CategoriesEvent {
    /** User tapped the back IconButton. Host pops the back stack. */
    data object BackRequested : CategoriesEvent
}

/**
 * ViewModel for scr_catlist1 (Category List + Add / Rename / Delete
 * dialogs).
 *
 *  - [state] carries a snapshot [CategoriesUiState] of every input + error.
 *  - [events] buffers one-shot nav signals (same precedent as Settings /
 *    Edit Expense).
 *  - The VM collects [CategoriesRepository.categories] from init so the
 *    screen renders Loading first, then hydrates when the repo emits.
 *  - `inFlight` guards the three write actions so the user can't
 *    double-tap Add/Save/Delete.
 */
@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val categoriesRepository: CategoriesRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CategoriesUiState())
    val state: StateFlow<CategoriesUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<CategoriesEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<CategoriesEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            categoriesRepository.categories.collect { result ->
                _state.update { current -> projectResultIntoState(current, result) }
            }
        }
    }

    /** User tapped Try again on the error state. Re-runs the fetch. */
    fun onRetry() {
        viewModelScope.launch { categoriesRepository.refresh() }
    }

    /** User tapped the back IconButton. Host handles the destination. */
    fun onBackRequested() {
        _events.tryEmit(CategoriesEvent.BackRequested)
    }

    // ---------------------------------------------------------------------
    // Dialog open / dismiss
    // ---------------------------------------------------------------------

    /** User tapped "Add category". Opens the Add dialog with an empty field. */
    fun onAddTapped() {
        if (_state.value.inFlight) return
        if (_state.value.mode is CategoriesMode.Loading) return
        if (_state.value.mode is CategoriesMode.Error) return
        _state.update { it.copy(pendingDialog = CategoryDialog.Add(), transientError = null) }
    }

    /** User tapped Rename on a row's overflow. Opens the dialog prefilled. */
    fun onRenameTapped(id: String) {
        if (_state.value.inFlight) return
        val items = (_state.value.mode as? CategoriesMode.Data)?.items ?: return
        val target = items.firstOrNull { it.id == id } ?: return
        _state.update {
            it.copy(
                pendingDialog = CategoryDialog.Rename(
                    categoryId = target.id,
                    categoryOriginalName = target.name,
                    draftName = target.name,
                ),
                transientError = null,
            )
        }
    }

    /** User tapped Delete on a row's overflow. Opens the confirm sheet. */
    fun onDeleteTapped(id: String) {
        if (_state.value.inFlight) return
        val items = (_state.value.mode as? CategoriesMode.Data)?.items ?: return
        val target = items.firstOrNull { it.id == id } ?: return
        _state.update {
            it.copy(
                pendingDialog = CategoryDialog.Delete(
                    categoryId = target.id,
                    categoryName = target.name,
                ),
                transientError = null,
            )
        }
    }

    /**
     * User typed inside the Add or Rename dialog. Clears any inline error
     * so it doesn't stick while the user is actively fixing it.
     */
    fun onDraftNameChange(raw: String) {
        _state.update { current ->
            val dialog = current.pendingDialog ?: return@update current
            val next: CategoryDialog = when (dialog) {
                is CategoryDialog.Add -> dialog.copy(draftName = raw, error = null)
                is CategoryDialog.Rename -> dialog.copy(draftName = raw, error = null)
                is CategoryDialog.Delete -> dialog
            }
            current.copy(pendingDialog = next)
        }
    }

    /** User tapped Cancel (or the scrim) on an open dialog. */
    fun onDismissDialog() {
        if (_state.value.inFlight) return
        _state.update { it.copy(pendingDialog = null) }
    }

    /** Host handled the transient error toast; clear so it doesn't re-fire. */
    fun onTransientErrorShown() {
        _state.update { it.copy(transientError = null) }
    }

    // ---------------------------------------------------------------------
    // Dialog confirms
    // ---------------------------------------------------------------------

    /** User tapped Add inside the Add dialog. Fires the repo call. */
    fun onConfirmAdd() {
        val current = _state.value
        val dialog = current.pendingDialog as? CategoryDialog.Add ?: return
        if (current.inFlight) return

        val trimmed = dialog.draftName.trim()
        if (trimmed.isEmpty()) {
            _state.update {
                it.copy(
                    pendingDialog = dialog.copy(error = CategoryNameError.Required),
                )
            }
            return
        }
        _state.update { it.copy(inFlight = true) }
        viewModelScope.launch {
            when (categoriesRepository.addCategory(trimmed)) {
                AddCategoryResult.Success -> _state.update {
                    it.copy(inFlight = false, pendingDialog = null)
                }
                AddCategoryResult.DuplicateName -> _state.update {
                    it.copy(
                        inFlight = false,
                        pendingDialog = dialog.copy(error = CategoryNameError.Duplicate),
                    )
                }
                AddCategoryResult.NetworkError -> _state.update {
                    it.copy(
                        inFlight = false,
                        pendingDialog = null,
                        transientError = CategoryTransientError.AddNetwork,
                    )
                }
                AddCategoryResult.ServerError -> _state.update {
                    it.copy(
                        inFlight = false,
                        pendingDialog = null,
                        transientError = CategoryTransientError.AddServer,
                    )
                }
            }
        }
    }

    /** User tapped Save inside the Rename dialog. Fires the repo call. */
    fun onConfirmRename() {
        val current = _state.value
        val dialog = current.pendingDialog as? CategoryDialog.Rename ?: return
        if (current.inFlight) return

        val trimmed = dialog.draftName.trim()
        if (trimmed.isEmpty()) {
            _state.update {
                it.copy(
                    pendingDialog = dialog.copy(error = CategoryNameError.Required),
                )
            }
            return
        }
        // No-op: same name as original -> close without a network call.
        // Case-only edits (e.g. "Housing" -> "HOUSING") intentionally
        // fall through to the repo call — upper-case-ing a label is a
        // real user intent, not a bug, so we let it persist rather
        // than silently discard it.
        if (trimmed.equals(dialog.categoryOriginalName, ignoreCase = false)) {
            _state.update { it.copy(pendingDialog = null) }
            return
        }
        _state.update { it.copy(inFlight = true) }
        viewModelScope.launch {
            when (categoriesRepository.renameCategory(dialog.categoryId, trimmed)) {
                RenameCategoryResult.Success -> _state.update {
                    it.copy(inFlight = false, pendingDialog = null)
                }
                RenameCategoryResult.DuplicateName -> _state.update {
                    it.copy(
                        inFlight = false,
                        pendingDialog = dialog.copy(error = CategoryNameError.Duplicate),
                    )
                }
                RenameCategoryResult.NetworkError -> _state.update {
                    it.copy(
                        inFlight = false,
                        pendingDialog = null,
                        transientError = CategoryTransientError.RenameNetwork,
                    )
                }
                RenameCategoryResult.ServerError -> _state.update {
                    it.copy(
                        inFlight = false,
                        pendingDialog = null,
                        transientError = CategoryTransientError.RenameServer,
                    )
                }
            }
        }
    }

    /** User tapped Delete inside the confirm sheet. Fires the repo call. */
    fun onConfirmDelete() {
        val current = _state.value
        val dialog = current.pendingDialog as? CategoryDialog.Delete ?: return
        if (current.inFlight) return
        _state.update { it.copy(inFlight = true) }
        viewModelScope.launch {
            when (categoriesRepository.deleteCategory(dialog.categoryId)) {
                DeleteCategoryResult.Success -> _state.update {
                    it.copy(inFlight = false, pendingDialog = null)
                }
                DeleteCategoryResult.NetworkError -> _state.update {
                    it.copy(
                        inFlight = false,
                        pendingDialog = null,
                        transientError = CategoryTransientError.DeleteNetwork,
                    )
                }
                DeleteCategoryResult.ServerError -> _state.update {
                    it.copy(
                        inFlight = false,
                        pendingDialog = null,
                        transientError = CategoryTransientError.DeleteServer,
                    )
                }
            }
        }
    }

    /**
     * Pure reducer: given the current UI state and a repository emission,
     * return the next UI state. Kept pure so Paparazzi fixtures can bypass
     * the Flow entirely by constructing a [CategoriesUiState] directly.
     *
     * The reducer preserves `pendingDialog`, `inFlight`, and
     * `transientError` because repo emissions can race with an open
     * dialog (e.g. a refresh landing while the user is mid-type).
     */
    private fun projectResultIntoState(
        current: CategoriesUiState,
        result: CategoriesResult,
    ): CategoriesUiState = when (result) {
        CategoriesResult.Loading -> current.copy(mode = CategoriesMode.Loading)
        is CategoriesResult.Data -> current.copy(
            mode = if (result.items.isEmpty()) {
                CategoriesMode.Empty
            } else {
                CategoriesMode.Data(result.items)
            },
        )
        is CategoriesResult.Error -> current.copy(
            mode = CategoriesMode.Error(result.reason),
        )
    }
}
