@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.spendly.android.ui.settings.currency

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.spendly.android.R
import com.spendly.android.data.currency.Currency
import com.spendly.android.data.currency.InMemoryCurrencyRepository
import com.spendly.android.ui.theme.SpendlyTheme
import com.spendly.android.ui.theme.SpendlyTokens

/** Test tags used by UI + screenshot tests on scr_crncy001. */
object CurrencyPickerTestTags {
    const val ROOT = "currency-picker-root"
    const val BACK = "currency-picker-back"
    const val SEARCH_FIELD = "currency-picker-search"
    const val LIST = "currency-picker-list"
    const val ROW_PREFIX = "currency-picker-row-"
    const val RADIO_PREFIX = "currency-picker-radio-"
    const val EMPTY_BLOCK = "currency-picker-empty"
}

/**
 * Currency picker — scr_crncy001.
 *
 * Mirrors the Settings + EditExpense architecture: a thin
 * [CurrencyPickerScreen] that binds to the Hilt ViewModel + drains
 * one-shot [CurrencyPickerEvent]s, plus a stateless
 * [CurrencyPickerContent] that renders every state deterministically for
 * Paparazzi. The host owns the "pop + show toast" decision — the
 * screen only decides *when* to fire NavigateBack.
 */
@Composable
fun CurrencyPickerScreen(
    onNavigateBack: () -> Unit,
    viewModel: CurrencyPickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val errorToastMessage = stringResource(R.string.currency_error_save_failed)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                CurrencyPickerEvent.NavigateBack -> onNavigateBack()
            }
        }
    }

    // Surface the transient save-failed toast whenever the VM sets it,
    // then clear it so a configuration change doesn't resurrect it.
    LaunchedEffect(state.errorToast) {
        if (state.errorToast == CurrencyErrorToast.SaveFailed) {
            snackbarHostState.showSnackbar(errorToastMessage)
            viewModel.onErrorConsumed()
        }
    }

    CurrencyPickerContent(
        state = state,
        onBack = viewModel::onBack,
        onQueryChange = viewModel::onQueryChange,
        onCurrencyTap = viewModel::onCurrencyTap,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Pure render surface for scr_crncy001. Every state the design spec
 * enumerates (st_crncdef1 / st_crncload / st_crncsrch / st_crncerr1)
 * renders here with no side effects, so Paparazzi snapshots each branch
 * deterministically. The Save-failed toast (st_crncerr1) is transient
 * and is driven by the stateful screen host — the picker body itself
 * only knows about `selectedCode` snapping back.
 */
@Composable
fun CurrencyPickerContent(
    state: CurrencyUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCurrencyTap: (String) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val title = stringResource(R.string.currency_title)
    val backCd = stringResource(R.string.currency_back_cd)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(CurrencyPickerTestTags.ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.semantics {
                            contentDescription = title
                            heading()
                        },
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .testTag(CurrencyPickerTestTags.BACK)
                            .semantics { contentDescription = backCd },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            // decorative — parent IconButton carries semantics.contentDescription.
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
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        CurrencyPickerBody(
            padding = innerPadding,
            state = state,
            onQueryChange = onQueryChange,
            onCurrencyTap = onCurrencyTap,
        )
    }
}

@Composable
private fun CurrencyPickerBody(
    padding: PaddingValues,
    state: CurrencyUiState,
    onQueryChange: (String) -> Unit,
    onCurrencyTap: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(
                horizontal = SpendlyTokens.spacing.space5,
                vertical = SpendlyTokens.spacing.space4,
            ),
    ) {
        SearchField(
            query = state.query,
            onQueryChange = onQueryChange,
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space4))

        // Design spec st_crncload: "SearchField and list render; selection
        // Radio is in indeterminate state." So we always render the list
        // (not a spinner over the whole body) and only let the radios
        // reflect the indeterminate flag. The empty block is reserved
        // for a hydrated-list search that returns zero rows (st_crncsrch
        // no-match branch); during Loading `allCurrencies` is already
        // seeded from the repo so this branch is not reachable there.
        if (state.mode == CurrencyPickerMode.Data && state.filteredCurrencies.isEmpty()) {
            EmptyBlock()
        } else {
            CurrencyList(
                currencies = state.filteredCurrencies,
                selectedCode = state.selectedCode,
                indeterminate = state.mode == CurrencyPickerMode.Loading,
                onCurrencyTap = onCurrencyTap,
            )
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val label = stringResource(R.string.currency_search_label)
    val cd = stringResource(R.string.currency_search_cd)
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text(label) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                // decorative — the OutlinedTextField's own semantics.contentDescription is set via the `.semantics { contentDescription = cd }` on the field below.
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(CurrencyPickerTestTags.SEARCH_FIELD)
            .semantics { contentDescription = cd },
    )
}

@Composable
private fun EmptyBlock() {
    val body = stringResource(R.string.currency_search_empty_body)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = SpendlyTokens.spacing.space7)
            .testTag(CurrencyPickerTestTags.EMPTY_BLOCK)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CurrencyList(
    currencies: List<Currency>,
    selectedCode: String?,
    indeterminate: Boolean,
    onCurrencyTap: (String) -> Unit,
) {
    val listState = rememberLazyListState()

    // Scroll the current selection into view on first composition. Only
    // scrolls while the selection is in the filtered view — a search
    // that filters the selected currency out should not jump the list.
    LaunchedEffect(selectedCode, currencies) {
        if (selectedCode == null) return@LaunchedEffect
        val idx = currencies.indexOfFirst { it.code == selectedCode }
        if (idx >= 0) {
            listState.scrollToItem(idx)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag(CurrencyPickerTestTags.LIST)
            .selectableGroup(),
    ) {
        items(currencies, key = { it.code }) { currency ->
            CurrencyRow(
                currency = currency,
                selected = currency.code == selectedCode,
                indeterminate = indeterminate,
                onTap = { onCurrencyTap(currency.code) },
            )
        }
    }
}

@Composable
private fun CurrencyRow(
    currency: Currency,
    selected: Boolean,
    indeterminate: Boolean,
    onTap: () -> Unit,
) {
    val rowTag = CurrencyPickerTestTags.ROW_PREFIX + currency.code
    val radioTag = CurrencyPickerTestTags.RADIO_PREFIX + currency.code
    val cdFormat = stringResource(R.string.currency_row_cd_format)
    val cdSelectedFormat = stringResource(R.string.currency_row_cd_selected_format)
    val contentDescription = if (selected) {
        cdSelectedFormat.format(currency.code, currency.name)
    } else {
        cdFormat.format(currency.code, currency.name)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            // Whole-row tap target, not just the Radio circle (a11y hard rule).
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onTap,
            )
            .padding(
                horizontal = SpendlyTokens.spacing.space2,
                vertical = SpendlyTokens.spacing.space3,
            )
            .testTag(rowTag)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = currency.code,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = currency.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RadioButton(
            // In the indeterminate / loading case the Radio renders
            // greyed-out and non-selectable — matches st_crncload's
            // "selection Radio is in indeterminate state" rule.
            selected = selected && !indeterminate,
            onClick = null, // row owns the click
            enabled = !indeterminate,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledSelectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledUnselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier
                .testTag(radioTag)
                // Radio is a presentational child — the Row carries the
                // real role + contentDescription. Clear so TalkBack
                // doesn't double-announce "Radio button".
                .clearAndSetSemantics { },
        )
    }
}

// -----------------------------------------------------------------------------
// Previews
// -----------------------------------------------------------------------------

private fun previewDataState(): CurrencyUiState {
    val catalog = InMemoryCurrencyRepository.CURRENCIES
    return CurrencyUiState(
        mode = CurrencyPickerMode.Data,
        allCurrencies = catalog,
        filteredCurrencies = catalog,
        selectedCode = "USD",
    )
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CurrencyPickerDefaultPreview() {
    SpendlyTheme {
        CurrencyPickerContent(
            state = previewDataState(),
            onBack = {}, onQueryChange = {}, onCurrencyTap = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CurrencyPickerLoadingPreview() {
    SpendlyTheme {
        CurrencyPickerContent(
            state = previewDataState().copy(mode = CurrencyPickerMode.Loading),
            onBack = {}, onQueryChange = {}, onCurrencyTap = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CurrencyPickerSearchPreview() {
    SpendlyTheme {
        val query = "pound"
        CurrencyPickerContent(
            state = previewDataState().copy(
                query = query,
                filteredCurrencies = filterCurrencies(
                    InMemoryCurrencyRepository.CURRENCIES,
                    query,
                ),
            ),
            onBack = {}, onQueryChange = {}, onCurrencyTap = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun CurrencyPickerSearchEmptyPreview() {
    SpendlyTheme {
        val query = "zzz"
        CurrencyPickerContent(
            state = previewDataState().copy(
                query = query,
                filteredCurrencies = emptyList(),
            ),
            onBack = {}, onQueryChange = {}, onCurrencyTap = {},
        )
    }
}
