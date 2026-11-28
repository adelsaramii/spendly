package com.spendly.android.ui.categories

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
 * Stub for the Categories tab inside the authenticated app shell.
 *
 * Real categories screen lands in a later ticket; this exists so the
 * bottom-nav Categories tab has a reachable destination.
 */
@Composable
fun CategoriesStubScreen(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("categories-stub-root"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(SpendlyTokens.spacing.space7),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.categories_stub),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
