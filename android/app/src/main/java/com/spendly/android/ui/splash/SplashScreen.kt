package com.spendly.android.ui.splash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.spendly.android.R
import com.spendly.android.ui.theme.SpendlyTheme
import com.spendly.android.ui.theme.SpendlyTokens

object SplashTestTags {
    const val ROOT = "splash-root"
    const val WORDMARK = "splash-wordmark"
    const val SPINNER = "splash-spinner"
}

/**
 * Splash screen for scr_splash01.
 *
 * Mirrors the PWA Splash composition: centered serif wordmark on the warm paper
 * brand surface, with a hairline spinner beneath. Routes to Sign In when no
 * refresh token is stored, Dashboard when one is present.
 */
@Composable
fun SplashScreen(
    onNavigateToSignIn: () -> Unit,
    onNavigateToDashboard: () -> Unit,
    viewModel: SplashViewModel = hiltViewModel(),
) {
    val destination by viewModel.destination.collectAsState()

    LaunchedEffect(destination) {
        when (destination) {
            SplashDestination.SignIn -> onNavigateToSignIn()
            SplashDestination.Dashboard -> onNavigateToDashboard()
            SplashDestination.Pending -> Unit
        }
    }

    SplashContent()
}

/**
 * Pure, state-less splash composable. Extracted so Paparazzi/preview/unit
 * screenshot tests can render it without a ViewModel.
 */
@Composable
fun SplashContent(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag(SplashTestTags.ROOT),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(SpendlyTokens.spacing.space7),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(SpendlyTokens.spacing.space7),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val wordmarkDescription = stringResource(R.string.splash_wordmark_description)
                Text(
                    text = stringResource(R.string.splash_wordmark),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .testTag(SplashTestTags.WORDMARK)
                        .semantics { contentDescription = wordmarkDescription },
                )
                CircularProgressIndicator(
                    strokeWidth = 1.dp,
                    modifier = Modifier
                        .size(20.dp)
                        .testTag(SplashTestTags.SPINNER),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SplashContentPreview() {
    SpendlyTheme { SplashContent() }
}
