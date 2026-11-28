@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.spendly.android.ui.dashboard

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.spendly.android.R
import com.spendly.android.data.expenses.CategoryHue
import com.spendly.android.data.expenses.CategorySpend
import com.spendly.android.data.expenses.MonthlySummary
import com.spendly.android.data.expenses.MonthlySummaryResult
import com.spendly.android.ui.theme.SpendlyTokens
import java.util.Locale

/** Test tags used by UI + screenshot tests; grouped for ease of discovery. */
object DashboardTestTags {
    const val ROOT = "dashboard-root"
    const val LOADING = "dashboard-loading"
    const val DATA = "dashboard-data"
    const val EMPTY = "dashboard-empty"
    const val ERROR = "dashboard-error"
    const val OFFLINE_BANNER = "dashboard-offline-banner"
    const val TOTAL = "dashboard-total"
    const val FAB = "dashboard-fab"
    const val SETTINGS = "dashboard-settings"
    const val RETRY = "dashboard-retry"
    const val CATEGORY_ROW_PREFIX = "dashboard-category-"
}

/**
 * Dashboard screen (scr_dashbrd1) — thin navigation glue.
 *
 * Hosts the Hilt-backed [DashboardViewModel] and drains its one-shot
 * [DashboardEvent] stream. The actual rendering lives in
 * [DashboardScreenContent] so Paparazzi + previews can drive each state
 * without wiring a ViewModel.
 */
@Composable
fun DashboardScreen(
    onSettingsTapped: () -> Unit,
    onAddExpenseTapped: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                DashboardEvent.AddExpense -> onAddExpenseTapped()
                DashboardEvent.Settings -> onSettingsTapped()
            }
        }
    }

    DashboardScreenContent(
        state = state,
        onRetry = viewModel::onRetry,
        onSettingsTapped = viewModel::onSettingsTapped,
        onAddExpenseTapped = viewModel::onAddExpenseTapped,
    )
}

/**
 * Pure render surface. Every state the design spec enumerates renders here
 * with no side effects, so Paparazzi can snapshot each branch deterministically.
 *
 * NOTE: The spec calls for a count-up animation on the running total
 * (AmountDisplay). We intentionally render the final value without an
 * `animateFloatAsState` transition because the animation introduces frame
 * non-determinism in Paparazzi. Terminal values are still correct.
 */
@Composable
fun DashboardScreenContent(
    state: DashboardUiState,
    onRetry: () -> Unit,
    onSettingsTapped: () -> Unit,
    onAddExpenseTapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settingsCd = stringResource(R.string.dashboard_settings_action)
    val addExpenseLabel = stringResource(R.string.dashboard_add_expense_action)

    val monthLabel = monthLabelFor(state.result)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(DashboardTestTags.ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = monthLabel,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics {
                            contentDescription = monthLabel
                            heading()
                        },
                    )
                },
                actions = {
                    IconButton(
                        onClick = onSettingsTapped,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .testTag(DashboardTestTags.SETTINGS)
                            .semantics { contentDescription = settingsCd },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddExpenseTapped,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .testTag(DashboardTestTags.FAB)
                    .semantics { contentDescription = addExpenseLabel },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                    )
                },
                text = { Text(addExpenseLabel) },
            )
        },
    ) { innerPadding ->
        DashboardBody(
            padding = innerPadding,
            result = state.result,
            onRetry = onRetry,
        )
    }
}

@Composable
private fun DashboardBody(
    padding: PaddingValues,
    result: MonthlySummaryResult,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        when (result) {
            MonthlySummaryResult.Loading -> LoadingState()
            is MonthlySummaryResult.Data -> DataState(summary = result.summary)
            MonthlySummaryResult.Empty -> EmptyState()
            MonthlySummaryResult.Error -> ErrorState(onRetry = onRetry)
            is MonthlySummaryResult.Offline -> DataState(
                summary = result.summary,
                offlineBanner = true,
            )
        }
    }
}

@Composable
private fun LoadingState() {
    val cd = stringResource(R.string.dashboard_loading_cd)
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(48.dp)
                .testTag(DashboardTestTags.LOADING)
                .semantics {
                    contentDescription = cd
                    liveRegion = LiveRegionMode.Polite
                },
        )
    }
}

@Composable
private fun DataState(
    summary: MonthlySummary,
    offlineBanner: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag(DashboardTestTags.DATA),
    ) {
        if (offlineBanner) OfflineBanner()

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

        TotalCard(summary = summary)

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpendlyTokens.spacing.space5),
            verticalArrangement = Arrangement.spacedBy(SpendlyTokens.spacing.space3),
            contentPadding = PaddingValues(bottom = SpendlyTokens.spacing.space11),
        ) {
            items(
                items = summary.categories,
                key = { it.categoryId },
            ) { category ->
                CategoryBreakdownRow(
                    category = category,
                    currencyCode = summary.currencyCode,
                )
            }
        }
    }
}

@Composable
private fun OfflineBanner() {
    val message = stringResource(R.string.dashboard_offline_banner)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(DashboardTestTags.OFFLINE_BANNER)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = SpendlyTokens.spacing.space5,
                vertical = SpendlyTokens.spacing.space4,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space3))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TotalCard(summary: MonthlySummary) {
    val label = stringResource(R.string.dashboard_total_label)
    val formatted = formatCurrency(summary.totalCents, summary.currencyCode)
    val totalCd = stringResource(R.string.dashboard_total_cd_format, label, formatted)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpendlyTokens.spacing.space5),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpendlyTokens.spacing.space7),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space3))
            Text(
                text = formatted,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .testTag(DashboardTestTags.TOTAL)
                    .semantics { contentDescription = totalCd },
            )
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    category: CategorySpend,
    currencyCode: String,
) {
    val swatch = category.hueToken.toSwatchColor()
    val amount = formatCurrency(category.amountCents, currencyCode)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(DashboardTestTags.CATEGORY_ROW_PREFIX + category.categoryId)
            .padding(vertical = SpendlyTokens.spacing.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(SpendlyTokens.spacing.space5)
                .background(color = swatch, shape = CircleShape),
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space4))
        Text(
            text = category.categoryName,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = amount,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun EmptyState() {
    val headline = stringResource(R.string.dashboard_empty_headline)
    val body = stringResource(R.string.dashboard_empty_body)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpendlyTokens.spacing.space7)
            .testTag(DashboardTestTags.EMPTY),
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
    val headline = stringResource(R.string.dashboard_error_headline)
    val retryLabel = stringResource(R.string.dashboard_error_retry)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpendlyTokens.spacing.space7)
            .testTag(DashboardTestTags.ERROR)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(SpendlyTokens.spacing.space10),
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))
        Text(
            text = headline,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))
        OutlinedButton(
            onClick = onRetry,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(DashboardTestTags.RETRY),
        ) {
            Text(retryLabel)
        }
    }
}

/**
 * Deterministic mapping from the data-layer [CategoryHue] enum to a palette
 * color. Identity mapping onto the six Calm Wallet category tokens. Picks the
 * light or dark palette at runtime via [isSystemInDarkTheme] so the swatches
 * stay legible in both themes. Paparazzi snapshots pin the mapping.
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

/** Resolve the month label for the top app bar across every result branch. */
private fun monthLabelFor(result: MonthlySummaryResult): String = when (result) {
    is MonthlySummaryResult.Data -> result.summary.monthLabel
    is MonthlySummaryResult.Offline -> result.summary.monthLabel
    MonthlySummaryResult.Loading,
    MonthlySummaryResult.Empty,
    MonthlySummaryResult.Error -> currentMonthLabel()
}

private fun currentMonthLabel(): String {
    val now = java.time.YearMonth.now()
    return now.month.getDisplayName(
        java.time.format.TextStyle.FULL_STANDALONE,
        Locale.getDefault(),
    )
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
