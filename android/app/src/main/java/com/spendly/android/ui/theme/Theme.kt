package com.spendly.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * The Spendly MaterialTheme binding.
 *
 * Colors come from the generated [LightColorScheme] / [DarkColorScheme] in
 * [Tokens.kt] — do not define raw color values here. Typography pulls font
 * sizes from [SpendlyTokens.textSizes] so Figma remains the single source of
 * truth; running `node scripts/sync-tokens.mjs` is the only path for changes.
 *
 * Font family bindings use the system defaults for now; a follow-up ticket
 * will add the Fraunces + Mona Sans font resources and swap these.
 */

private val DisplaySerif: FontFamily = FontFamily.Serif
private val BodySans: FontFamily = FontFamily.SansSerif

private val SpendlyTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplaySerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = SpendlyTokens.textSizes.size32,
        lineHeight = SpendlyTokens.lineHeights.lh38,
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplaySerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = SpendlyTokens.textSizes.size24,
        lineHeight = SpendlyTokens.lineHeights.lh30,
    ),
    titleMedium = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Medium,
        fontSize = SpendlyTokens.textSizes.size16,
        lineHeight = SpendlyTokens.lineHeights.lh22,
    ),
    bodyLarge = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Normal,
        fontSize = SpendlyTokens.textSizes.size16,
        lineHeight = SpendlyTokens.lineHeights.lh22,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Normal,
        fontSize = SpendlyTokens.textSizes.size14,
        lineHeight = SpendlyTokens.lineHeights.lh18,
    ),
    labelLarge = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Medium,
        fontSize = SpendlyTokens.textSizes.size16,
        lineHeight = SpendlyTokens.lineHeights.lh22,
    ),
    labelSmall = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Medium,
        fontSize = SpendlyTokens.textSizes.size12,
        lineHeight = SpendlyTokens.lineHeights.lh16,
    ),
)

@Composable
fun SpendlyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colors,
        typography = SpendlyTypography,
        content = content,
    )
}
