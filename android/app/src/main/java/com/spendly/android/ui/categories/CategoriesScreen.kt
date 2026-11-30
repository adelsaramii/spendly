@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.spendly.android.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.spendly.android.data.categories.Category
import com.spendly.android.data.expenses.CategoryHue
import com.spendly.android.ui.theme.SpendlyTheme
import com.spendly.android.ui.theme.SpendlyTokens
import com.spendly.android.ui.theme.toSwatchColor
import kotlinx.coroutines.delay

/** Test tags used by UI + screenshot tests on scr_catlist1. */
object CategoriesTestTags {
    const val ROOT = "categories-root"
    const val BACK = "categories-back"
    const val ADD_FOOTER = "categories-add-footer"
    const val LIST = "categories-list"
    const val SKELETON_PREFIX = "categories-skeleton-"
    const val EMPTY = "categories-empty"
    const val ERROR = "categories-error"
    const val ERROR_RETRY = "categories-error-retry"
    const val TRANSIENT_ERROR = "categories-transient-error"
    const val ROW_PREFIX = "categories-row-"
    const val OVERFLOW_PREFIX = "categories-row-overflow-"
    const val MENU_RENAME_PREFIX = "categories-menu-rename-"
    const val MENU_DELETE_PREFIX = "categories-menu-delete-"
    const val ADD_DIALOG = "categories-add-dialog"
    const val RENAME_DIALOG = "categories-rename-dialog"
    const val DELETE_DIALOG = "categories-delete-dialog"
    const val NAME_FIELD = "categories-name-field"
    const val NAME_ERROR = "categories-name-error"
    const val DIALOG_CANCEL = "categories-dialog-cancel"
    const val DIALOG_PRIMARY = "categories-dialog-primary"
    const val DIALOG_DELETE_CONFIRM = "categories-dialog-delete-confirm"
}

/**
 * Categories screen — scr_catlist1.
 *
 * Mirrors the Settings + Edit Expense architecture: a thin [CategoriesScreen]
 * that binds to the Hilt ViewModel + drains one-shot [CategoriesEvent]s,
 * plus a stateless [CategoriesContent] that renders every state
 * deterministically for Paparazzi.
 *
 * Presentation: shipped as a full-screen route (`/settings/categories`),
 * pushed from Settings. The Add Category affordance is a footer text
 * button (not a FAB) because the FAB pattern is reserved for expenses
 * per the design spec.
 */
@Composable
fun CategoriesScreen(
    onNavigateBack: (() -> Unit)? = null,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(onNavigateBack) {
        if (onNavigateBack != null) {
            viewModel.events.collect { event ->
                when (event) {
                    CategoriesEvent.BackRequested -> onNavigateBack()
                }
            }
        }
    }

    CategoriesContent(
        state = state,
        onAddTap = viewModel::onAddTapped,
        onRenameTap = viewModel::onRenameTapped,
        onDeleteTap = viewModel::onDeleteTapped,
        onDraftChange = viewModel::onDraftNameChange,
        onDismiss = viewModel::onDismissDialog,
        onConfirmAdd = viewModel::onConfirmAdd,
        onConfirmRename = viewModel::onConfirmRename,
        onConfirmDelete = viewModel::onConfirmDelete,
        onRetry = viewModel::onRetry,
        onBack = if (onNavigateBack != null) viewModel::onBackRequested else null,
        onTransientErrorShown = viewModel::onTransientErrorShown,
    )
}

/**
 * Pure render surface for scr_catlist1. Every state the design spec
 * enumerates (default/loading/empty/error + add/rename/delete dialogs)
 * renders here with no side effects, so Paparazzi snapshots each branch
 * deterministically.
 */
@Composable
fun CategoriesContent(
    state: CategoriesUiState,
    onAddTap: () -> Unit,
    onRenameTap: (String) -> Unit,
    onDeleteTap: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirmAdd: () -> Unit,
    onConfirmRename: () -> Unit,
    onConfirmDelete: () -> Unit,
    onRetry: () -> Unit,
    onBack: (() -> Unit)? = null,
    onTransientErrorShown: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.categories_title)
    val backCd = stringResource(R.string.categories_back_cd)
    val addLabel = stringResource(R.string.categories_add_action)

    val addEnabled = state.pendingDialog == null &&
        !state.inFlight &&
        state.mode !is CategoriesMode.Loading &&
        state.mode !is CategoriesMode.Error

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(CategoriesTestTags.ROOT),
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
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .testTag(CategoriesTestTags.BACK)
                                .semantics { contentDescription = backCd },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                // decorative — parent IconButton carries semantics.contentDescription.
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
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
        CategoriesBody(
            padding = innerPadding,
            state = state,
            onAddTap = onAddTap,
            onRenameTap = onRenameTap,
            onDeleteTap = onDeleteTap,
            onRetry = onRetry,
            addLabel = addLabel,
            addEnabled = addEnabled,
        )
    }

    when (val dialog = state.pendingDialog) {
        is CategoryDialog.Add -> AddCategoryDialog(
            dialog = dialog,
            inFlight = state.inFlight,
            onDraftChange = onDraftChange,
            onDismiss = onDismiss,
            onConfirm = onConfirmAdd,
        )
        is CategoryDialog.Rename -> RenameCategoryDialog(
            dialog = dialog,
            inFlight = state.inFlight,
            onDraftChange = onDraftChange,
            onDismiss = onDismiss,
            onConfirm = onConfirmRename,
        )
        is CategoryDialog.Delete -> ConfirmDeleteCategoryDialog(
            dialog = dialog,
            inFlight = state.inFlight,
            onDismiss = onDismiss,
            onConfirm = onConfirmDelete,
        )
        null -> Unit
    }

    // Auto-dismiss the transient-error banner after the Material
    // Snackbar-default short-duration beat (matches the Snackbar
    // precedent in Settings / SignIn / ForgotPassword). The banner
    // renders inline above the list so Paparazzi can snapshot it, but
    // after the keyed delay we call `onTransientErrorShown` so the VM
    // clears `transientError` and the host doesn't accumulate stale
    // errors.
    if (state.transientError != null) {
        LaunchedEffect(state.transientError) {
            delay(TRANSIENT_ERROR_DURATION_MS)
            onTransientErrorShown()
        }
    }
}

@Composable
private fun CategoriesBody(
    padding: PaddingValues,
    state: CategoriesUiState,
    onAddTap: () -> Unit,
    onRenameTap: (String) -> Unit,
    onDeleteTap: (String) -> Unit,
    onRetry: () -> Unit,
    addLabel: String,
    addEnabled: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        if (state.transientError != null) {
            TransientErrorBanner(error = state.transientError)
        }
        Box(modifier = Modifier.weight(1f)) {
            when (val mode = state.mode) {
                CategoriesMode.Loading -> LoadingList()
                CategoriesMode.Empty -> EmptyBlock()
                is CategoriesMode.Error -> ErrorBlock(onRetry = onRetry)
                is CategoriesMode.Data -> CategoryList(
                    items = mode.items,
                    enabled = state.pendingDialog == null && !state.inFlight,
                    onRenameTap = onRenameTap,
                    onDeleteTap = onDeleteTap,
                )
            }
        }
        AddFooter(
            label = addLabel,
            enabled = addEnabled,
            onTap = onAddTap,
        )
    }
}

@Composable
private fun LoadingList() {
    val loadingCd = stringResource(R.string.categories_loading_cd)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpendlyTokens.spacing.space5)
            .semantics { contentDescription = loadingCd },
    ) {
        repeat(SKELETON_ROW_COUNT) { index ->
            SkeletonRow(index = index)
            if (index < SKELETON_ROW_COUNT - 1) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = DIVIDER_ALPHA),
                )
            }
        }
    }
}

@Composable
private fun SkeletonRow(index: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = SpendlyTokens.spacing.space3)
            .testTag(CategoriesTestTags.SKELETON_PREFIX + index),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(SpendlyTokens.spacing.space5)
                .background(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SKELETON_ALPHA),
                    shape = CircleShape,
                ),
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space4))
        Box(
            modifier = Modifier
                .widthIn(min = 160.dp)
                .size(width = 160.dp, height = 16.dp)
                .background(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SKELETON_ALPHA),
                    shape = RoundedCornerShape(SpendlyTokens.radius.radiusSm),
                ),
        )
    }
}

@Composable
private fun EmptyBlock() {
    val headline = stringResource(R.string.categories_empty_headline)
    val body = stringResource(R.string.categories_empty_body)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpendlyTokens.spacing.space7)
            .testTag(CategoriesTestTags.EMPTY)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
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
    }
}

@Composable
private fun ErrorBlock(onRetry: () -> Unit) {
    val headline = stringResource(R.string.categories_error_headline)
    val body = stringResource(R.string.categories_error_body)
    val retryLabel = stringResource(R.string.categories_error_retry)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpendlyTokens.spacing.space7)
            .testTag(CategoriesTestTags.ERROR)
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
                .testTag(CategoriesTestTags.ERROR_RETRY),
        ) {
            Text(retryLabel)
        }
    }
}

@Composable
private fun CategoryList(
    items: List<Category>,
    enabled: Boolean,
    onRenameTap: (String) -> Unit,
    onDeleteTap: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendlyTokens.spacing.space5)
            .testTag(CategoriesTestTags.LIST),
    ) {
        items(items, key = { it.id }) { category ->
            CategoryRow(
                category = category,
                enabled = enabled,
                onRename = { onRenameTap(category.id) },
                onDelete = { onDeleteTap(category.id) },
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = DIVIDER_ALPHA),
            )
        }
    }
}

@Composable
private fun CategoryRow(
    category: Category,
    enabled: Boolean,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by rememberSaveable(category.id) { mutableStateOf(false) }
    val overflowCdFormat = stringResource(R.string.categories_row_overflow_cd_format)
    val rowCdFormat = stringResource(R.string.categories_row_cd_format)
    val renameLabel = stringResource(R.string.categories_row_rename)
    val deleteLabel = stringResource(R.string.categories_row_delete)
    val rowCd = rowCdFormat.format(category.name)
    val overflowCd = overflowCdFormat.format(category.name)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = SpendlyTokens.spacing.space3)
            .testTag(CategoriesTestTags.ROW_PREFIX + category.id)
            .semantics(mergeDescendants = false) { contentDescription = rowCd },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategorySwatch(hue = category.hue)
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space4))
        Text(
            text = category.name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(
                onClick = { if (enabled) menuOpen = true },
                enabled = enabled,
                modifier = Modifier
                    .testTag(CategoriesTestTags.OVERFLOW_PREFIX + category.id)
                    .semantics {
                        contentDescription = overflowCd
                        role = Role.Button
                    },
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    // decorative — parent IconButton carries semantics.contentDescription.
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text(renameLabel) },
                    onClick = {
                        menuOpen = false
                        onRename()
                    },
                    modifier = Modifier.testTag(CategoriesTestTags.MENU_RENAME_PREFIX + category.id),
                )
                DropdownMenuItem(
                    text = { Text(deleteLabel) },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                    modifier = Modifier.testTag(CategoriesTestTags.MENU_DELETE_PREFIX + category.id),
                )
            }
        }
    }
}

@Composable
private fun CategorySwatch(hue: CategoryHue) {
    val color = hue.toSwatchColor()
    Box(
        modifier = Modifier
            .size(SpendlyTokens.spacing.space5)
            .background(color = color, shape = CircleShape),
    )
}

@Composable
private fun AddFooter(label: String, enabled: Boolean, onTap: () -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = DIVIDER_ALPHA))
    TextButton(
        onClick = onTap,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = SpendlyTokens.spacing.space5)
            .testTag(CategoriesTestTags.ADD_FOOTER)
            .semantics { contentDescription = label },
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun TransientErrorBanner(error: CategoryTransientError) {
    val message = stringResource(
        when (error) {
            CategoryTransientError.AddNetwork -> R.string.categories_error_add_network
            CategoryTransientError.AddServer -> R.string.categories_error_add_server
            CategoryTransientError.RenameNetwork -> R.string.categories_error_rename_network
            CategoryTransientError.RenameServer -> R.string.categories_error_rename_server
            CategoryTransientError.DeleteNetwork -> R.string.categories_error_delete_network
            CategoryTransientError.DeleteServer -> R.string.categories_error_delete_server
        },
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SpendlyTokens.spacing.space4)
            .testTag(CategoriesTestTags.TRANSIENT_ERROR)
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

@Composable
private fun AddCategoryDialog(
    dialog: CategoryDialog.Add,
    inFlight: Boolean,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val title = stringResource(R.string.categories_add_dialog_title)
    val cancelLabel = stringResource(R.string.categories_dialog_cancel)
    val addLabel = stringResource(R.string.categories_dialog_add)
    CategoryNameDialog(
        testTag = CategoriesTestTags.ADD_DIALOG,
        title = title,
        draftName = dialog.draftName,
        error = dialog.error,
        primaryLabel = addLabel,
        cancelLabel = cancelLabel,
        inFlight = inFlight,
        onDraftChange = onDraftChange,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun RenameCategoryDialog(
    dialog: CategoryDialog.Rename,
    inFlight: Boolean,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val title = stringResource(R.string.categories_rename_dialog_title)
    val cancelLabel = stringResource(R.string.categories_dialog_cancel)
    val saveLabel = stringResource(R.string.categories_dialog_save)
    CategoryNameDialog(
        testTag = CategoriesTestTags.RENAME_DIALOG,
        title = title,
        draftName = dialog.draftName,
        error = dialog.error,
        primaryLabel = saveLabel,
        cancelLabel = cancelLabel,
        inFlight = inFlight,
        onDraftChange = onDraftChange,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/**
 * Shared dialog used by both Add + Rename. Primary button fires
 * [onConfirm] (which the VM routes to the right action). Cancel sits in
 * the dismissButton slot so the AlertDialog default-focus (confirmButton)
 * lands on the primary CTA — Add/Save — matching the design spec's
 * "primary Button" state description.
 *
 * Inline error announces via a `liveRegion = Polite` text below the
 * field so TalkBack reads it when it appears.
 */
@Composable
private fun CategoryNameDialog(
    testTag: String,
    title: String,
    draftName: String,
    error: CategoryNameError?,
    primaryLabel: String,
    cancelLabel: String,
    inFlight: Boolean,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val label = stringResource(R.string.categories_name_label)
    val requiredError = stringResource(R.string.categories_error_name_required)
    val duplicateError = stringResource(R.string.categories_error_name_duplicate)
    val errorMessage = when (error) {
        CategoryNameError.Required -> requiredError
        CategoryNameError.Duplicate -> duplicateError
        null -> null
    }

    AlertDialog(
        onDismissRequest = { if (!inFlight) onDismiss() },
        modifier = Modifier.testTag(testTag),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = onDraftChange,
                    label = { Text(label) },
                    singleLine = true,
                    enabled = !inFlight,
                    isError = error != null,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(CategoriesTestTags.NAME_FIELD),
                )
                if (errorMessage != null) {
                    Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space2))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .testTag(CategoriesTestTags.NAME_ERROR)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !inFlight && draftName.trim().isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(CategoriesTestTags.DIALOG_PRIMARY),
            ) {
                if (inFlight) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(primaryLabel)
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !inFlight,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(CategoriesTestTags.DIALOG_CANCEL),
            ) {
                Text(cancelLabel)
            }
        },
    )
}

/**
 * Destructive confirm dialog for Delete. Uses the Cancel-in-confirmButton
 * trick (same as EditExpense's ConfirmDeleteDialog) so AlertDialog's
 * default focus lands on the safe choice first.
 */
@Composable
private fun ConfirmDeleteCategoryDialog(
    dialog: CategoryDialog.Delete,
    inFlight: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val heading = stringResource(R.string.categories_delete_dialog_title)
    val body = stringResource(R.string.categories_delete_dialog_body)
    val cancelLabel = stringResource(R.string.categories_dialog_cancel)
    val deleteLabel = stringResource(R.string.categories_delete_dialog_confirm)
    val sheetCd = stringResource(R.string.categories_delete_dialog_sheet_cd)

    AlertDialog(
        onDismissRequest = { if (!inFlight) onDismiss() },
        modifier = Modifier
            .testTag(CategoriesTestTags.DELETE_DIALOG)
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
        // Cancel in confirmButton slot -> first in tab order -> default focus.
        // Delete lives in dismissButton slot per the Settings / EditExpense
        // destructive-confirm pattern.
        confirmButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !inFlight,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(CategoriesTestTags.DIALOG_CANCEL),
            ) {
                Text(cancelLabel)
            }
        },
        dismissButton = {
            Button(
                onClick = onConfirm,
                enabled = !inFlight,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(CategoriesTestTags.DIALOG_DELETE_CONFIRM),
            ) {
                if (inFlight) {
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

private const val SKELETON_ROW_COUNT: Int = 3
private const val SKELETON_ALPHA: Float = 0.24f
private const val DIVIDER_ALPHA: Float = 0.4f

/**
 * Transient-error banner auto-dismiss duration (ms). Matches Material's
 * `SnackbarDuration.Short` (~4s) — same beat as Settings' Snackbars so
 * the whole app shares a consistent toast cadence.
 */
private const val TRANSIENT_ERROR_DURATION_MS: Long = 4000L

// -----------------------------------------------------------------------------
// Previews
// -----------------------------------------------------------------------------

private val PREVIEW_ITEMS: List<Category> = listOf(
    Category("cat_housing", "Housing", CategoryHue.Clay, isBuiltIn = true),
    Category("cat_groceries", "Groceries", CategoryHue.Moss, isBuiltIn = true),
    Category("cat_dining", "Dining out", CategoryHue.Rose, isBuiltIn = true),
    Category("cat_transport", "Transport", CategoryHue.Slate, isBuiltIn = true),
    Category("cat_subs", "Subscriptions", CategoryHue.Olive, isBuiltIn = true),
    Category("cat_misc", "Misc", CategoryHue.Ochre, isBuiltIn = true),
)

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CategoriesDefaultPreview() {
    SpendlyTheme {
        CategoriesContent(
            state = CategoriesUiState(mode = CategoriesMode.Data(PREVIEW_ITEMS)),
            onAddTap = {}, onRenameTap = {}, onDeleteTap = {},
            onDraftChange = {}, onDismiss = {},
            onConfirmAdd = {}, onConfirmRename = {}, onConfirmDelete = {},
            onRetry = {}, onBack = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CategoriesLoadingPreview() {
    SpendlyTheme {
        CategoriesContent(
            state = CategoriesUiState(mode = CategoriesMode.Loading),
            onAddTap = {}, onRenameTap = {}, onDeleteTap = {},
            onDraftChange = {}, onDismiss = {},
            onConfirmAdd = {}, onConfirmRename = {}, onConfirmDelete = {},
            onRetry = {}, onBack = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CategoriesEmptyPreview() {
    SpendlyTheme {
        CategoriesContent(
            state = CategoriesUiState(mode = CategoriesMode.Empty),
            onAddTap = {}, onRenameTap = {}, onDeleteTap = {},
            onDraftChange = {}, onDismiss = {},
            onConfirmAdd = {}, onConfirmRename = {}, onConfirmDelete = {},
            onRetry = {}, onBack = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CategoriesErrorPreview() {
    SpendlyTheme {
        CategoriesContent(
            state = CategoriesUiState(mode = CategoriesMode.Error("network")),
            onAddTap = {}, onRenameTap = {}, onDeleteTap = {},
            onDraftChange = {}, onDismiss = {},
            onConfirmAdd = {}, onConfirmRename = {}, onConfirmDelete = {},
            onRetry = {}, onBack = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CategoriesAddDialogPreview() {
    SpendlyTheme {
        CategoriesContent(
            state = CategoriesUiState(
                mode = CategoriesMode.Data(PREVIEW_ITEMS),
                pendingDialog = CategoryDialog.Add(),
            ),
            onAddTap = {}, onRenameTap = {}, onDeleteTap = {},
            onDraftChange = {}, onDismiss = {},
            onConfirmAdd = {}, onConfirmRename = {}, onConfirmDelete = {},
            onRetry = {}, onBack = {},
        )
    }
}
