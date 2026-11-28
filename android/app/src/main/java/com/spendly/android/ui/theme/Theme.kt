package com.spendly.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The Spendly MaterialTheme binding.
 *
 * Only exposes the tokens that are referenced today (Splash + stub screens).
 * As screens land in later tickets the color scheme + typography will grow —
 * add entries derived from [SpendlyTokens], never raw hex.
 */

private val SpendlyLightColors = lightColorScheme(
    primary = SpendlyTokens.ColorsLight.accentDefault,
    onPrimary = SpendlyTokens.ColorsLight.contentOnAccent,
    secondary = SpendlyTokens.ColorsLight.contentSecondary,
    onSecondary = SpendlyTokens.ColorsLight.contentOnAccent,
    background = SpendlyTokens.ColorsLight.surfaceCanvas,
    onBackground = SpendlyTokens.ColorsLight.contentPrimary,
    surface = SpendlyTokens.ColorsLight.surfaceCanvas,
    onSurface = SpendlyTokens.ColorsLight.contentPrimary,
    surfaceVariant = SpendlyTokens.ColorsLight.surfaceRaised,
    onSurfaceVariant = SpendlyTokens.ColorsLight.contentSecondary,
    outline = SpendlyTokens.ColorsLight.borderSubtle,
    error = SpendlyTokens.ColorsLight.feedbackDangerFg,
    onError = Color.White,
)

// Dark slice is intentionally minimal — the design spec patches dark mode but
// the first release ships light-only; dark values stay here so the theme still
// resolves if the system is set to dark.
private val SpendlyDarkColors = darkColorScheme(
    primary = SpendlyTokens.ColorsLight.accentDefault,
    onPrimary = SpendlyTokens.ColorsLight.contentOnAccent,
    background = Color(0xFF1E1B15),
    onBackground = Color(0xFFF6F1E7),
    surface = Color(0xFF1E1B15),
    onSurface = Color(0xFFF6F1E7),
)

// Font family bindings use the system defaults for now. task_gue5yghh adds the
// Fraunces + Mona Sans font resources and swaps these.
private val DisplaySerif: FontFamily = FontFamily.Serif
private val BodySans: FontFamily = FontFamily.SansSerif

private val SpendlyTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplaySerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = SpendlyTokens.textSizes.size40,
        letterSpacing = (-0.02).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplaySerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = SpendlyTokens.textSizes.size28,
    ),
    titleMedium = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Medium,
        fontSize = SpendlyTokens.textSizes.size20,
    ),
    bodyLarge = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Normal,
        fontSize = SpendlyTokens.textSizes.size16,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Normal,
        fontSize = SpendlyTokens.textSizes.size14,
    ),
    labelLarge = TextStyle(
        fontFamily = BodySans,
        fontWeight = FontWeight.Medium,
        fontSize = SpendlyTokens.textSizes.size16,
    ),
)

@Composable
fun SpendlyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) SpendlyDarkColors else SpendlyLightColors
    MaterialTheme(
        colorScheme = colors,
        typography = SpendlyTypography,
        content = content,
    )
}
