@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.spendly.android.ui.expenses.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.spendly.android.R
import com.spendly.android.data.expenses.CategoryDescriptor
import com.spendly.android.data.expenses.CategoryHue
import com.spendly.android.ui.theme.SpendlyTheme
import com.spendly.android.ui.theme.SpendlyTokens
import com.spendly.android.ui.theme.toSwatchColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Test tags used by UI + screenshot tests on scr_editexp1. */
object EditExpenseTestTags {
    const val ROOT = "edit-expense-root"
    const val CLOSE = "edit-expense-close"
    const val SAVE = "edit-expense-save"
    const val SAVE_SPINNER = "edit-expense-save-spinner"
    const val FETCH_SPINNER = "edit-expense-fetch-spinner"
    const val FETCH_ERROR = "edit-expense-fetch-error"
    const val FETCH_ERROR_RETRY = "edit-expense-fetch-error-retry"
    const val AMOUNT_FIELD = "edit-expense-amount"
    const val AMOUNT_ERROR = "edit-expense-amount-error"
    const val CATEGORY_GRID = "edit-expense-category-grid"
    const val CATEGORY_CHIP_PREFIX = "edit-expense-category-chip-"
    const val CATEGORY_ERROR = "edit-expense-category-error"
    const val DATE_ROW = "edit-expense-date-row"
    const val DATE_CHANGE = "edit-expense-date-change"
    const val NOTE_FIELD = "edit-expense-note"
    const val GLOBAL_ERROR = "edit-expense-global-error"
    const val DELETE_BUTTON = "edit-expense-delete"
    const val CONFIRM_SHEET = "edit-expense-confirm-sheet"
    const val CONFIRM_CANCEL = "edit-expense-confirm-cancel"
    const val CONFIRM_DELETE = "edit-expense-confirm-delete"
}

/**
 * Edit Expense screen — scr_editexp1.
 *
 * Mirrors the Add Expense architecture: a thin [EditExpenseScreen] that
 * binds to the Hilt ViewModel + drains one-shot events, plus a stateless
 * [EditExpenseScreenContent] that renders every state deterministically
 * for Paparazzi.
 *
 * Presentation: shipped as a full-screen route (`/expenses/edit/{id}`), same
 * tradeoff as Add Expense — upgrades to a ModalBottomSheet when the
 * Quick-Add FAB ticket (story_qpqqn1dd) lands.
 *
 * `onSaved` / `onDeleted` are separated so the host can dispatch different
 * toasts ("Updated." vs "Deleted.") when it pops back.
 */
@Composable
fun EditExpenseScreen(
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: EditExpenseViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                EditExpenseEvent.DismissWithSaveSuccess -> onSaved()
                EditExpenseEvent.DismissWithDeleteSuccess -> onDeleted()
                EditExpenseEvent.DismissCancelled -> onDismiss()
            }
        }
    }

    EditExpenseScreenContent(
        state = state,
        onAmountChanged = viewModel::onAmountChanged,
        onAmountBlur = viewModel::onAmountBlur,
        onCategorySelected = viewModel::onCategorySelected,
        onDateChanged = viewModel::onDateChanged,
        onNoteChanged = viewModel::onNoteChanged,
        onSave = viewModel::onSave,
        onClose = viewModel::onClose,
        onDeleteTapped = viewModel::onDeleteTapped,
        onConfirmDeleteCancel = viewModel::onConfirmDeleteCancel,
        onConfirmDelete = viewModel::onConfirmDelete,
        onRetryFetch = viewModel::onRetryFetch,
    )
}

/**
 * Pure render surface for scr_editexp1. Every state the design spec
 * enumerates (default/loading/validation_failed/success/error/confirm_delete)
 * renders here with no side effects, so Paparazzi snapshots each branch
 * deterministically.
 *
 * `autoFocus` is overridden to `false` in Paparazzi tests so the focus halo
 * doesn't drift between runs.
 */
@Composable
fun EditExpenseScreenContent(
    state: EditExpenseUiState,
    onAmountChanged: (String) -> Unit,
    onAmountBlur: () -> Unit,
    onCategorySelected: (String) -> Unit,
    onDateChanged: (LocalDate) -> Unit,
    onNoteChanged: (String) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onDeleteTapped: () -> Unit,
    onConfirmDeleteCancel: () -> Unit,
    onConfirmDelete: () -> Unit,
    onRetryFetch: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = true,
) {
    val title = stringResource(R.string.edit_expense_title)
    val closeCd = stringResource(R.string.edit_expense_close_cd)
    val saveLabel = stringResource(R.string.edit_expense_save_action)
    val savingCd = stringResource(R.string.edit_expense_saving_cd)
    val amountFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.mode, state.isSaving) {
        if (autoFocus && state.mode is EditExpenseScreenMode.Form && !state.isSaving) {
            amountFocusRequester.requestFocus()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(EditExpenseTestTags.ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics {
                            contentDescription = title
                            heading()
                        },
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        enabled = !state.isSaving && !state.isDeleting,
                        modifier = Modifier
                            .testTag(EditExpenseTestTags.CLOSE)
                            .semantics { contentDescription = closeCd },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            // decorative — parent IconButton carries semantics.contentDescription.
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = onSave,
                        enabled = state.canSubmit,
                        modifier = Modifier
                            .padding(end = SpendlyTokens.spacing.space3)
                            .heightIn(min = 40.dp)
                            .testTag(EditExpenseTestTags.SAVE)
                            .semantics {
                                contentDescription = saveLabel
                                if (state.isSaving) stateDescription = savingCd
                            },
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .size(20.dp)
                                    .testTag(EditExpenseTestTags.SAVE_SPINNER),
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(saveLabel)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        EditExpenseBody(
            padding = innerPadding,
            state = state,
            amountFocusRequester = amountFocusRequester,
            onAmountChanged = onAmountChanged,
            onAmountBlur = onAmountBlur,
            onCategorySelected = onCategorySelected,
            onDateChanged = onDateChanged,
            onNoteChanged = onNoteChanged,
            onDeleteTapped = onDeleteTapped,
            onRetryFetch = onRetryFetch,
        )
    }

    if (state.showConfirmDelete) {
        ConfirmDeleteDialog(
            onCancel = onConfirmDeleteCancel,
            onConfirm = onConfirmDelete,
            isDeleting = state.isDeleting,
        )
    }
}

@Composable
private fun EditExpenseBody(
    padding: PaddingValues,
    state: EditExpenseUiState,
    amountFocusRequester: FocusRequester,
    onAmountChanged: (String) -> Unit,
    onAmountBlur: () -> Unit,
    onCategorySelected: (String) -> Unit,
    onDateChanged: (LocalDate) -> Unit,
    onNoteChanged: (String) -> Unit,
    onDeleteTapped: () -> Unit,
    onRetryFetch: () -> Unit,
) {
    when (state.mode) {
        EditExpenseScreenMode.Fetching -> FetchingBlock(padding)
        EditExpenseScreenMode.FetchFailed -> FetchErrorBlock(padding, onRetry = onRetryFetch)
        EditExpenseScreenMode.Form -> FormBlock(
            padding = padding,
            state = state,
            amountFocusRequester = amountFocusRequester,
            onAmountChanged = onAmountChanged,
            onAmountBlur = onAmountBlur,
            onCategorySelected = onCategorySelected,
            onDateChanged = onDateChanged,
            onNoteChanged = onNoteChanged,
            onDeleteTapped = onDeleteTapped,
        )
    }
}

@Composable
private fun FetchingBlock(padding: PaddingValues) {
    val loadingCd = stringResource(R.string.edit_expense_loading_cd)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .testTag(EditExpenseTestTags.FETCH_SPINNER)
            .semantics { contentDescription = loadingCd },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SpendlyTokens.spacing.space7),
        )
    }
}

@Composable
private fun FetchErrorBlock(padding: PaddingValues, onRetry: () -> Unit) {
    val headline = stringResource(R.string.edit_expense_error_fetch_headline)
    val body = stringResource(R.string.edit_expense_error_fetch_body)
    val retryLabel = stringResource(R.string.edit_expense_error_fetch_retry)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(SpendlyTokens.spacing.space7)
            .testTag(EditExpenseTestTags.FETCH_ERROR)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Warning,
            // decorative — adjacent heading Text already announces the error state.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SpendlyTokens.spacing.space10),
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))
        Text(
            text = headline,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space3))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))
        OutlinedButton(
            onClick = onRetry,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(EditExpenseTestTags.FETCH_ERROR_RETRY),
        ) {
            Text(retryLabel)
        }
    }
}

@Composable
private fun FormBlock(
    padding: PaddingValues,
    state: EditExpenseUiState,
    amountFocusRequester: FocusRequester,
    onAmountChanged: (String) -> Unit,
    onAmountBlur: () -> Unit,
    onCategorySelected: (String) -> Unit,
    onDateChanged: (LocalDate) -> Unit,
    onNoteChanged: (String) -> Unit,
    onDeleteTapped: () -> Unit,
) {
    val fieldsEnabled = !state.isSaving && !state.isDeleting

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = SpendlyTokens.spacing.space5,
                vertical = SpendlyTokens.spacing.space5,
            ),
    ) {
        if (state.globalError != null) {
            GlobalErrorBlock(error = state.globalError)
            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))
        }

        AmountInput(
            value = state.amountInput,
            enabled = fieldsEnabled,
            error = state.amountError,
            focusRequester = amountFocusRequester,
            onChange = onAmountChanged,
            onBlur = onAmountBlur,
        )

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

        CategoryPicker(
            categories = state.categories,
            selectedId = state.selectedCategoryId,
            enabled = fieldsEnabled,
            error = state.categoryError,
            onSelect = onCategorySelected,
        )

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

        DateRow(
            date = state.date,
            enabled = fieldsEnabled,
            onChange = onDateChanged,
        )

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

        NoteField(
            value = state.note,
            enabled = fieldsEnabled,
            onChange = onNoteChanged,
        )

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space9))

        DeleteExpenseRegion(
            enabled = fieldsEnabled,
            onDelete = onDeleteTapped,
        )
    }
}

@Composable
private fun AmountInput(
    value: String,
    enabled: Boolean,
    error: EditAmountError?,
    focusRequester: FocusRequester,
    onChange: (String) -> Unit,
    onBlur: () -> Unit,
) {
    val label = stringResource(R.string.edit_expense_amount_label)
    val isError = error != null

    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        isError = isError,
        prefix = { Text("$") },
        textStyle = MaterialTheme.typography.displaySmall.copy(
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        ),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next,
        ),
        supportingText = if (isError) {
            {
                Text(
                    text = stringResource(error!!.stringRes()),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .testTag(EditExpenseTestTags.AMOUNT_ERROR)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { if (!it.isFocused) onBlur() }
            .testTag(EditExpenseTestTags.AMOUNT_FIELD),
    )
}

@Composable
private fun CategoryPicker(
    categories: List<CategoryDescriptor>,
    selectedId: String?,
    enabled: Boolean,
    error: EditCategoryError?,
    onSelect: (String) -> Unit,
) {
    val label = stringResource(R.string.edit_expense_category_label)
    val errorMessage = stringResource(R.string.edit_expense_category_error_required)

    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space3))

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(EditExpenseTestTags.CATEGORY_GRID),
        horizontalArrangement = Arrangement.spacedBy(SpendlyTokens.spacing.space3),
        verticalArrangement = Arrangement.spacedBy(SpendlyTokens.spacing.space3),
    ) {
        categories.forEach { category ->
            val selected = category.id == selectedId
            FilterChip(
                selected = selected,
                onClick = { onSelect(category.id) },
                enabled = enabled,
                leadingIcon = { CategorySwatch(hue = category.hueToken) },
                label = { Text(category.name) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = enabled,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outline,
                    selectedBorderColor = MaterialTheme.colorScheme.primary,
                    selectedBorderWidth = 2.dp,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(EditExpenseTestTags.CATEGORY_CHIP_PREFIX + category.id),
            )
        }
    }

    if (error != null) {
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space2))
        Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .testTag(EditExpenseTestTags.CATEGORY_ERROR)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun CategorySwatch(hue: CategoryHue) {
    val color = hue.toSwatchColor()
    Box(
        modifier = Modifier
            .size(SpendlyTokens.spacing.space4)
            .background(color = color, shape = CircleShape),
    )
}

@Composable
private fun DateRow(
    date: LocalDate,
    enabled: Boolean,
    onChange: (LocalDate) -> Unit,
) {
    val label = stringResource(R.string.edit_expense_date_label)
    val changeLabel = stringResource(R.string.edit_expense_date_change_action)
    // TODO(scr_editexp1 date-picker): real DatePickerDialog follow-up — currently
    //  ratchets forward only, mirroring Add Expense. Users cannot pick an earlier
    //  date until the follow-up lands; the AC on story_7wm1qheo's "User can update
    //  any field" is only satisfied in the forward direction for now.
    val onChangeTapped: () -> Unit = { onChange(date.plusDays(1)) }
    val formattedDate = remember(date) {
        date.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault()))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(EditExpenseTestTags.DATE_ROW),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space1))
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
        }
        OutlinedButton(
            onClick = onChangeTapped,
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(EditExpenseTestTags.DATE_CHANGE),
            shape = RoundedCornerShape(SpendlyTokens.radius.radiusMd),
        ) {
            Text(changeLabel)
        }
    }
}

@Composable
private fun NoteField(
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    val label = stringResource(R.string.edit_expense_note_label)
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = false,
        minLines = 2,
        maxLines = 4,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Done,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .testTag(EditExpenseTestTags.NOTE_FIELD),
    )
}

@Composable
private fun DeleteExpenseRegion(enabled: Boolean, onDelete: () -> Unit) {
    val label = stringResource(R.string.edit_expense_delete_action)
    val helper = stringResource(R.string.edit_expense_delete_helper)
    val combinedCd = "$label. $helper"
    Column(modifier = Modifier.fillMaxWidth()) {
        TextButton(
            onClick = onDelete,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(EditExpenseTestTags.DELETE_BUTTON)
                .semantics { contentDescription = combinedCd },
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
            ),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space1))
        // Visually-hidden helper that still participates in the a11y tree
        // via the Button's semantics above. We render it visibly too so the
        // destructive affordance reads clearly on screen per the design spec.
        Text(
            text = helper,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpendlyTokens.spacing.space4),
        )
    }
}

@Composable
private fun GlobalErrorBlock(error: EditExpenseGlobalError) {
    val message = stringResource(
        when (error) {
            EditExpenseGlobalError.SaveNetwork,
            EditExpenseGlobalError.SaveServer,
            -> R.string.edit_expense_error_save
            EditExpenseGlobalError.DeleteNetwork,
            EditExpenseGlobalError.DeleteServer,
            -> R.string.edit_expense_error_delete
        },
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(EditExpenseTestTags.GLOBAL_ERROR)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(SpendlyTokens.spacing.space4),
        )
    }
}

/**
 * Destructive-safe confirmation dialog. We render an AlertDialog instead of
 * a ModalBottomSheet because the Edit Expense screen is currently a
 * full-screen route (no sheet host); the AlertDialog gives the same
 * focus-trap-on-Cancel semantics without pulling in a bottom-sheet runtime
 * dependency on this slice.
 */
@Composable
private fun ConfirmDeleteDialog(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    isDeleting: Boolean,
) {
    val heading = stringResource(R.string.edit_expense_confirm_heading)
    val body = stringResource(R.string.edit_expense_confirm_body)
    val cancelLabel = stringResource(R.string.edit_expense_confirm_cancel)
    val deleteLabel = stringResource(R.string.edit_expense_confirm_delete)
    val sheetCd = stringResource(R.string.edit_expense_confirm_sheet_cd)

    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier
            .testTag(EditExpenseTestTags.CONFIRM_SHEET)
            .semantics { contentDescription = sheetCd },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        // Dismiss button rendered on the *right* of an AlertDialog is the
        // destructive action; a11y note on the design spec asks us to put
        // focus on Cancel first (safer default). AlertDialog's default
        // focus ordering is confirm -> dismiss, so we swap the slots: our
        // "Cancel" uses the confirmButton slot (first in the tab order)
        // and "Delete" uses the dismissButton slot (second).
        confirmButton = {
            OutlinedButton(
                onClick = onCancel,
                enabled = !isDeleting,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(EditExpenseTestTags.CONFIRM_CANCEL),
            ) {
                Text(cancelLabel)
            }
        },
        dismissButton = {
            Button(
                onClick = onConfirm,
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(EditExpenseTestTags.CONFIRM_DELETE),
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    Text(deleteLabel)
                }
            }
        },
    )
}

private fun EditAmountError.stringRes(): Int = when (this) {
    EditAmountError.Required -> R.string.edit_expense_amount_error_required
    EditAmountError.Invalid -> R.string.edit_expense_amount_error_invalid
    EditAmountError.NotPositive -> R.string.edit_expense_amount_error_not_positive
}

// -----------------------------------------------------------------------------
// Previews
// -----------------------------------------------------------------------------

private val PREVIEW_ORIGINAL: EditExpenseUiState.OriginalSnapshot =
    EditExpenseUiState.OriginalSnapshot(
        amountCents = 1650L,
        categoryId = "cat_dining",
        dateIso = "2026-11-24",
        note = "Lunch with Priya",
    )

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun EditExpenseDefaultPreview() {
    SpendlyTheme {
        EditExpenseScreenContent(
            state = EditExpenseUiState(
                mode = EditExpenseScreenMode.Form,
                amountInput = "16.50",
                amountCents = 1650L,
                selectedCategoryId = "cat_dining",
                date = LocalDate.of(2026, 11, 24),
                note = "Lunch with Priya",
                original = PREVIEW_ORIGINAL,
                categories = com.spendly.android.data.expenses.InMemoryExpensesRepository
                    .ADD_EXPENSE_CATEGORIES,
            ),
            onAmountChanged = {}, onAmountBlur = {},
            onCategorySelected = {}, onDateChanged = {},
            onNoteChanged = {}, onSave = {}, onClose = {},
            onDeleteTapped = {}, onConfirmDeleteCancel = {}, onConfirmDelete = {},
            onRetryFetch = {},
            autoFocus = false,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun EditExpenseLoadingPreview() {
    SpendlyTheme {
        EditExpenseScreenContent(
            state = EditExpenseUiState(mode = EditExpenseScreenMode.Fetching),
            onAmountChanged = {}, onAmountBlur = {},
            onCategorySelected = {}, onDateChanged = {},
            onNoteChanged = {}, onSave = {}, onClose = {},
            onDeleteTapped = {}, onConfirmDeleteCancel = {}, onConfirmDelete = {},
            onRetryFetch = {},
            autoFocus = false,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun EditExpenseConfirmDeletePreview() {
    SpendlyTheme {
        EditExpenseScreenContent(
            state = EditExpenseUiState(
                mode = EditExpenseScreenMode.Form,
                amountInput = "16.50",
                amountCents = 1650L,
                selectedCategoryId = "cat_dining",
                date = LocalDate.of(2026, 11, 24),
                note = "Lunch with Priya",
                original = PREVIEW_ORIGINAL,
                showConfirmDelete = true,
                categories = com.spendly.android.data.expenses.InMemoryExpensesRepository
                    .ADD_EXPENSE_CATEGORIES,
            ),
            onAmountChanged = {}, onAmountBlur = {},
            onCategorySelected = {}, onDateChanged = {},
            onNoteChanged = {}, onSave = {}, onClose = {},
            onDeleteTapped = {}, onConfirmDeleteCancel = {}, onConfirmDelete = {},
            onRetryFetch = {},
            autoFocus = false,
        )
    }
}
