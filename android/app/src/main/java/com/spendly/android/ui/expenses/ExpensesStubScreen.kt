package com.spendly.android.ui.expenses

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.spendly.android.R
import com.spendly.android.ui.theme.SpendlyTokens

/**
 * Stub for the Expenses tab inside the authenticated app shell.
 *
 * Real expenses screen (list + filters) lands in a later ticket; this exists
 * so the bottom-nav Expenses tab has a reachable destination.
 */
@Composable
fun ExpensesStubScreen(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("expenses-stub-root"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(SpendlyTokens.spacing.space7),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.expenses_stub),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
