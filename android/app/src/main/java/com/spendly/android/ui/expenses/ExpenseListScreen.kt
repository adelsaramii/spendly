@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.spendly.android.ui.expenses

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.spendly.android.R
import com.spendly.android.data.expenses.CategoryHue
import com.spendly.android.data.expenses.DayLabel
import com.spendly.android.data.expenses.Expense
import com.spendly.android.data.expenses.ExpenseDayGroup
import com.spendly.android.data.expenses.ExpenseListResult
import com.spendly.android.ui.theme.SpendlyTokens
import java.util.Locale

/** Test tags used by UI + screenshot tests; grouped for ease of discovery. */
object ExpenseListTestTags {
    const val ROOT = "expense-list-root"
    const val LOADING = "expense-list-loading"
    const val DATA = "expense-list-data"
    const val EMPTY = "expense-list-empty"
    const val ERROR = "expense-list-error"
    const val FAB = "expense-list-fab"
    const val RETRY = "expense-list-retry"
    const val ROW_PREFIX = "expense-list-row-"
    const val DAY_HEADER_PREFIX = "expense-list-day-"
}

/**
 * Expense List screen (scr_explist1) — thin navigation glue.
 *
 * Hosts the Hilt-backed [ExpenseListViewModel] and drains its one-shot
 * [ExpenseListEvent] stream. Rendering lives in [ExpenseListScreenContent]
 * so Paparazzi + previews can drive each state without wiring a ViewModel.
 */
@Composable
fun ExpenseListScreen(
    onExpenseTapped: (String) -> Unit,
    onAddExpenseTapped: () -> Unit,
    viewModel: ExpenseListViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ExpenseListEvent.EditExpense -> onExpenseTapped(event.expenseId)
                ExpenseListEvent.AddExpense -> onAddExpenseTapped()
            }
        }
    }

    ExpenseListScreenContent(
        state = state,
        onRetry = viewModel::onRetry,
        onExpenseTapped = viewModel::onExpenseTapped,
        onAddExpenseTapped = viewModel::onAddExpenseTapped,
    )
}

/**
 * Pure render surface for scr_explist1. Every state the design spec
 * enumerates (default/loading/empty/error) renders here with no side
 * effects, so Paparazzi snapshots each branch deterministically.
 */
@Composable
fun ExpenseListScreenContent(
    state: ExpenseListUiState,
    onRetry: () -> Unit,
    onExpenseTapped: (String) -> Unit,
    onAddExpenseTapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.expense_list_title)
    val addLabel = stringResource(R.string.expense_list_add_action)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(ExpenseListTestTags.ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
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
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
                if (state.result is ExpenseListResult.Loading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddExpenseTapped,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .testTag(ExpenseListTestTags.FAB)
                    .semantics { contentDescription = addLabel },
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                )
            }
        },
    ) { innerPadding ->
        ExpenseListBody(
            padding = innerPadding,
            result = state.result,
            onRetry = onRetry,
            onExpenseTapped = onExpenseTapped,
        )
    }
}

@Composable
private fun ExpenseListBody(
    padding: PaddingValues,
    result: ExpenseListResult,
    onRetry: () -> Unit,
    onExpenseTapped: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        when (result) {
            ExpenseListResult.Loading -> LoadingState()
            is ExpenseListResult.Data -> DataState(
                groups = result.groups,
                onExpenseTapped = onExpenseTapped,
            )
            ExpenseListResult.Empty -> EmptyState()
            ExpenseListResult.Error -> ErrorState(onRetry = onRetry)
        }
    }
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag(ExpenseListTestTags.LOADING)
            .padding(horizontal = SpendlyTokens.spacing.space5),
        verticalArrangement = Arrangement.spacedBy(SpendlyTokens.spacing.space3),
    ) {
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))
        repeat(5) { SkeletonRow() }
    }
}

@Composable
private fun SkeletonRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = SpendlyTokens.spacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 6.dp, height = 36.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(SpendlyTokens.radius.radiusLg),
                ),
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space4))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(width = 120.dp, height = 14.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(SpendlyTokens.radius.radiusSm),
                    ),
            )
            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space2))
            Box(
                modifier = Modifier
                    .size(width = 180.dp, height = 10.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(SpendlyTokens.radius.radiusSm),
                    ),
            )
        }
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 14.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(SpendlyTokens.radius.radiusSm),
                ),
        )
    }
}

@Composable
private fun DataState(
    groups: List<ExpenseDayGroup>,
    onExpenseTapped: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag(ExpenseListTestTags.DATA),
        contentPadding = PaddingValues(
            start = SpendlyTokens.spacing.space5,
            end = SpendlyTokens.spacing.space5,
            top = SpendlyTokens.spacing.space3,
            bottom = SpendlyTokens.spacing.space11,
        ),
    ) {
        groups.forEach { group ->
            stickyHeader(key = "header_${group.dateIso}") {
                DayHeader(label = group.dayLabel, dateIso = group.dateIso)
            }
            itemsIndexed(
                items = group.expenses,
                key = { _, e -> e.id },
            ) { index, expense ->
                ExpenseRow(
                    expense = expense,
                    onExpenseTapped = onExpenseTapped,
                )
                if (index < group.expenses.lastIndex) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DayHeader(label: DayLabel, dateIso: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ExpenseListTestTags.DAY_HEADER_PREFIX + dateIso),
        color = MaterialTheme.colorScheme.background,
    ) {
        Text(
            text = label.toText(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(
                    top = SpendlyTokens.spacing.space5,
                    bottom = SpendlyTokens.spacing.space3,
                )
                .semantics { heading() },
        )
    }
}

/**
 * Resolve a repository-emitted [DayLabel] into a displayable string. Keeps
 * localisation at the UI boundary — the repository never holds a literal.
 */
@Composable
private fun DayLabel.toText(): String = when (this) {
    DayLabel.Today -> stringResource(R.string.expense_list_day_today)
    DayLabel.Yesterday -> stringResource(R.string.expense_list_day_yesterday)
    is DayLabel.Absolute -> formatted
}

@Composable
private fun ExpenseRow(
    expense: Expense,
    onExpenseTapped: (String) -> Unit,
) {
    val amount = formatCurrency(expense.amountCents, expense.currencyCode)
    val notePreview = expense.note?.take(60).orEmpty()
    val rowCd = if (notePreview.isBlank()) {
        stringResource(
            R.string.expense_row_cd_format_no_note,
            expense.categoryName,
            amount,
        )
    } else {
        stringResource(
            R.string.expense_row_cd_format_with_note,
            expense.categoryName,
            amount,
            notePreview,
        )
    }
    val swatch = expense.hueToken.toSwatchColor()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(ExpenseListTestTags.ROW_PREFIX + expense.id)
            .clickable { onExpenseTapped(expense.id) }
            .semantics {
                role = Role.Button
                contentDescription = rowCd
            }
            .padding(vertical = SpendlyTokens.spacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 6.dp, height = 36.dp)
                .background(
                    color = swatch,
                    shape = RoundedCornerShape(SpendlyTokens.radius.radiusLg),
                ),
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space4))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = expense.categoryName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Medium,
            )
            if (notePreview.isNotBlank()) {
                Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space1))
                Text(
                    text = notePreview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space3))
        AmountDisplay(amount = amount)
    }
}

@Composable
private fun AmountDisplay(amount: String) {
    Text(
        text = amount,
        style = MaterialTheme.typography.bodyLarge.copy(
            fontFeatureSettings = "tnum",
        ),
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun EmptyState() {
    val headline = stringResource(R.string.expense_list_empty_headline)
    val body = stringResource(R.string.expense_list_empty_body)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpendlyTokens.spacing.space7)
            .testTag(ExpenseListTestTags.EMPTY),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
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
    }
}

@Composable
private fun ErrorState(onRetry: () -> Unit) {
    val headline = stringResource(R.string.expense_list_error_headline)
    val body = stringResource(R.string.expense_list_error_body)
    val retryLabel = stringResource(R.string.expense_list_error_retry)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpendlyTokens.spacing.space7)
            .testTag(ExpenseListTestTags.ERROR)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Warning,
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
                .testTag(ExpenseListTestTags.RETRY),
        ) {
            Text(retryLabel)
        }
    }
}

/**
 * Deterministic mapping from the data-layer [CategoryHue] enum to a palette
 * color. Keeps the swatch resolution local to the Expense List for now —
 * Dashboard has its own copy. When a third screen needs it we'll lift this
 * into a shared `theme` helper.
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

/**
 * Format an amount in minor units ("cents") into a display string. USD renders
 * with a leading "$", everything else prepends the ISO currency code — good
 * enough for an MVP before a locale-aware ICU formatter lands.
 */
private fun formatCurrency(amountCents: Long, currencyCode: String): String {
    val major = amountCents / 100.0
    return if (currencyCode.equals("USD", ignoreCase = true)) {
        "$" + "%,.2f".format(Locale.US, major)
    } else {
        currencyCode + " " + "%,.2f".format(Locale.US, major)
    }
}
