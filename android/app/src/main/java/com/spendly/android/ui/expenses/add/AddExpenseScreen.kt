@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.spendly.android.ui.expenses.add

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Test tags used by UI + screenshot tests. */
object AddExpenseTestTags {
    const val ROOT = "add-expense-root"
    const val CLOSE = "add-expense-close"
    const val SAVE = "add-expense-save"
    const val SAVE_SPINNER = "add-expense-save-spinner"
    const val AMOUNT_FIELD = "add-expense-amount"
    const val AMOUNT_ERROR = "add-expense-amount-error"
    const val CATEGORY_GRID = "add-expense-category-grid"
    const val CATEGORY_CHIP_PREFIX = "add-expense-category-chip-"
    const val CATEGORY_ERROR = "add-expense-category-error"
    const val DATE_ROW = "add-expense-date-row"
    const val DATE_CHANGE = "add-expense-date-change"
    const val NOTE_FIELD = "add-expense-note"
    const val GLOBAL_ERROR = "add-expense-global-error"
}

/**
 * Add Expense screen — scr_addexpn1.
 *
 * Note: the design spec calls for a bottom-sheet presentation but this slice
 * ships the screen as a full-screen route to keep Paparazzi deterministic
 * and dodge the full-screen-dialog-vs-sheet rabbit-hole. The nav layer will
 * upgrade this to a ModalBottomSheet when the Quick-Add FAB
 * (story_qpqqn1dd) lands and we need the sheet dismissal behaviour.
 */
@Composable
fun AddExpenseScreen(
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    viewModel: AddExpenseViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                AddExpenseEvent.DismissWithSuccess -> onSaved()
                AddExpenseEvent.DismissCancelled -> onDismiss()
            }
        }
    }

    AddExpenseScreenContent(
        state = state,
        onAmountChanged = viewModel::onAmountChanged,
        onAmountBlur = viewModel::onAmountBlur,
        onCategorySelected = viewModel::onCategorySelected,
        onDateChanged = viewModel::onDateChanged,
        onNoteChanged = viewModel::onNoteChanged,
        onSave = viewModel::onSave,
        onClose = viewModel::onClose,
    )
}

/**
 * Pure render surface for scr_addexpn1. Every state the design spec
 * enumerates (default/loading/success/validation_failed/error) renders here
 * with no side effects, so Paparazzi snapshots each branch deterministically.
 *
 * `autoFocus` is overridden to `false` in Paparazzi tests so the focus halo
 * doesn't drift between runs.
 */
@Composable
fun AddExpenseScreenContent(
    state: AddExpenseUiState,
    onAmountChanged: (String) -> Unit,
    onAmountBlur: () -> Unit,
    onCategorySelected: (String) -> Unit,
    onDateChanged: (LocalDate) -> Unit,
    onNoteChanged: (String) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = true,
) {
    val title = stringResource(R.string.add_expense_title)
    val closeCd = stringResource(R.string.add_expense_close_cd)
    val saveLabel = stringResource(R.string.add_expense_save_action)
    val savingCd = stringResource(R.string.add_expense_loading_cd)
    val amountFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (autoFocus && !state.isSaving) {
            amountFocusRequester.requestFocus()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(AddExpenseTestTags.ROOT),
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
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .testTag(AddExpenseTestTags.CLOSE)
                            .semantics { contentDescription = closeCd },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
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
                            .testTag(AddExpenseTestTags.SAVE)
                            .semantics {
                                contentDescription = if (state.isSaving) savingCd else saveLabel
                            },
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .size(20.dp)
                                    .testTag(AddExpenseTestTags.SAVE_SPINNER),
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
        AddExpenseBody(
            padding = innerPadding,
            state = state,
            amountFocusRequester = amountFocusRequester,
            onAmountChanged = onAmountChanged,
            onAmountBlur = onAmountBlur,
            onCategorySelected = onCategorySelected,
            onDateChanged = onDateChanged,
            onNoteChanged = onNoteChanged,
        )
    }
}

@Composable
private fun AddExpenseBody(
    padding: PaddingValues,
    state: AddExpenseUiState,
    amountFocusRequester: FocusRequester,
    onAmountChanged: (String) -> Unit,
    onAmountBlur: () -> Unit,
    onCategorySelected: (String) -> Unit,
    onDateChanged: (LocalDate) -> Unit,
    onNoteChanged: (String) -> Unit,
) {
    val fieldsEnabled = !state.isSaving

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
    }
}

@Composable
private fun AmountInput(
    value: String,
    enabled: Boolean,
    error: AmountError?,
    focusRequester: FocusRequester,
    onChange: (String) -> Unit,
    onBlur: () -> Unit,
) {
    val label = stringResource(R.string.add_expense_amount_label)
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
                        .testTag(AddExpenseTestTags.AMOUNT_ERROR)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { if (!it.isFocused && value.isNotEmpty()) onBlur() }
            .testTag(AddExpenseTestTags.AMOUNT_FIELD)
            .semantics { role = Role.Button },
    )
}

@Composable
private fun CategoryPicker(
    categories: List<CategoryDescriptor>,
    selectedId: String?,
    enabled: Boolean,
    error: CategoryError?,
    onSelect: (String) -> Unit,
) {
    val label = stringResource(R.string.add_expense_category_label)
    val errorMessage = stringResource(R.string.add_expense_category_error_required)

    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space3))

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(AddExpenseTestTags.CATEGORY_GRID),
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
                    .testTag(AddExpenseTestTags.CATEGORY_CHIP_PREFIX + category.id),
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
                .testTag(AddExpenseTestTags.CATEGORY_ERROR)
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
    val label = stringResource(R.string.add_expense_date_label)
    val changeLabel = stringResource(R.string.add_expense_date_change_action)
    // The date-picker dialog is intentionally not wired here (see screen
    // header note on the ModalBottomSheet upgrade); the row still exposes a
    // Change button so the ViewModel + a11y tree stay aligned with the
    // design spec. Tapping Change nudges the date by one day for the moment
    // — a stand-in that's trivially replaced by a DatePickerDialog when the
    // sheet upgrade lands.
    val onChangeTapped: () -> Unit = remember(date, onChange) {
        { onChange(date.plusDays(1)) }
    }
    val formattedDate = remember(date) {
        date.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault()))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(AddExpenseTestTags.DATE_ROW),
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
                .testTag(AddExpenseTestTags.DATE_CHANGE),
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
    val label = stringResource(R.string.add_expense_note_label)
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
            .testTag(AddExpenseTestTags.NOTE_FIELD),
    )
}

@Composable
private fun GlobalErrorBlock(error: AddExpenseGlobalError) {
    val message = stringResource(
        when (error) {
            AddExpenseGlobalError.Network -> R.string.add_expense_error_network
            AddExpenseGlobalError.Server -> R.string.add_expense_error_server
        },
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(AddExpenseTestTags.GLOBAL_ERROR)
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
 * Resolve the data-layer [CategoryHue] to a palette color. Local copy of the
 * Expense List mapping — when a fourth screen needs it we'll lift this into
 * a shared helper.
 */
@Composable
private fun CategoryHue.toSwatchColor(): Color {
    val dark = isSystemInDarkTheme()
    return when (this) {
        CategoryHue.Rose -> if (dark) SpendlyTokens.ColorsDark.categoryRose else SpendlyTokens.ColorsLight.categoryRose
        CategoryHue.Ochre -> if (dark) SpendlyTokens.ColorsDark.categoryOchre else SpendlyTokens.ColorsLight.categoryOchre
        CategoryHue.Moss -> if (dark) SpendlyTokens.ColorsDark.categoryMoss else SpendlyTokens.ColorsLight.categoryMoss
        CategoryHue.Clay -> if (dark) SpendlyTokens.ColorsDark.categoryClay else SpendlyTokens.ColorsLight.categoryClay
        CategoryHue.Slate -> if (dark) SpendlyTokens.ColorsDark.categorySlate else SpendlyTokens.ColorsLight.categorySlate
        CategoryHue.Olive -> if (dark) SpendlyTokens.ColorsDark.categoryOlive else SpendlyTokens.ColorsLight.categoryOlive
    }
}

private fun AmountError.stringRes(): Int = when (this) {
    AmountError.Required -> R.string.add_expense_amount_error_required
    AmountError.Invalid -> R.string.add_expense_amount_error_invalid
    AmountError.NotPositive -> R.string.add_expense_amount_error_not_positive
}

// -----------------------------------------------------------------------------
// Previews
// -----------------------------------------------------------------------------

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun AddExpenseDefaultPreview() {
    SpendlyTheme {
        AddExpenseScreenContent(
            state = AddExpenseUiState(
                categories = com.spendly.android.data.expenses.InMemoryExpensesRepository
                    .ADD_EXPENSE_CATEGORIES,
            ),
            onAmountChanged = {}, onAmountBlur = {},
            onCategorySelected = {}, onDateChanged = {},
            onNoteChanged = {}, onSave = {}, onClose = {},
            autoFocus = false,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun AddExpenseLoadingPreview() {
    SpendlyTheme {
        AddExpenseScreenContent(
            state = AddExpenseUiState(
                amountInput = "12.50",
                amountCents = 1250L,
                selectedCategoryId = "cat_dining",
                note = "Dinner takeout",
                isSaving = true,
                categories = com.spendly.android.data.expenses.InMemoryExpensesRepository
                    .ADD_EXPENSE_CATEGORIES,
            ),
            onAmountChanged = {}, onAmountBlur = {},
            onCategorySelected = {}, onDateChanged = {},
            onNoteChanged = {}, onSave = {}, onClose = {},
            autoFocus = false,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun AddExpenseErrorPreview() {
    SpendlyTheme {
        AddExpenseScreenContent(
            state = AddExpenseUiState(
                amountInput = "12.50",
                amountCents = 1250L,
                selectedCategoryId = "cat_dining",
                globalError = AddExpenseGlobalError.Network,
                categories = com.spendly.android.data.expenses.InMemoryExpensesRepository
                    .ADD_EXPENSE_CATEGORIES,
            ),
            onAmountChanged = {}, onAmountBlur = {},
            onCategorySelected = {}, onDateChanged = {},
            onNoteChanged = {}, onSave = {}, onClose = {},
            autoFocus = false,
        )
    }
}
