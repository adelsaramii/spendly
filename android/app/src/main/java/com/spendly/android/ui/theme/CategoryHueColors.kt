package com.spendly.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.spendly.android.data.expenses.CategoryHue

/**
 * Shared mapping from the data-layer [CategoryHue] enum to a palette color.
 *
 * Previously inlined as a private `toSwatchColor()` in each of the Dashboard,
 * Expense List, and Add Expense screens — lifted here so the three (and any
 * future) call sites read from one source of truth. Picks the light or dark
 * palette at runtime via [isSystemInDarkTheme]; Paparazzi snapshots pin the
 * mapping across both themes.
 */
@Composable
fun CategoryHue.toSwatchColor(): Color {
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
