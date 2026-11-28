package com.spendly.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Spendly — Calm Wallet design tokens, Android slice.
 *
 * STUB: mirrors `.software-factory/design/system.json` and the PWA
 * `pwa/src/styles/tokens.css`. task_gue5yghh ships the generator that rewrites
 * this file plus [tokens.xml]; the values here are frozen for now so downstream
 * tickets have a stable surface to code against.
 */
object SpendlyTokens {

    // ---- Colors (Light) ---------------------------------------------------
    object ColorsLight {
        val surfaceCanvas: Color = Color(0xFFF6F1E7) // neutral-50
        val surfaceRaised: Color = Color(0xFFFDFBF6) // neutral-0
        val surfaceSunken: Color = Color(0xFFEFE8D9) // neutral-100
        val surfaceOverlay: Color = Color(0xFFFDFBF6) // neutral-0

        val contentPrimary: Color = Color(0xFF1E1B15) // neutral-900
        val contentSecondary: Color = Color(0xFF4D473B) // neutral-700
        val contentTertiary: Color = Color(0xFF8E8471) // neutral-500
        val contentOnAccent: Color = Color(0xFFFDFBF6) // neutral-0
        val contentDisabled: Color = Color(0xFFB8AC91) // neutral-400

        val borderSubtle: Color = Color(0xFFB8AC91) // neutral-400 (patched)
        val borderStrong: Color = Color(0xFFD3C9B1) // neutral-300
        val borderFocus: Color = Color(0xFFB8793A) // amber-500

        val accentDefault: Color = Color(0xFF7E4E27) // amber-700 (patched)
        val accentHover: Color = Color(0xFF9C632F) // amber-600
        val accentPressed: Color = Color(0xFF3B2513) // amber-900
        val accentSubtleBg: Color = Color(0xFFF5E2C7) // amber-100

        val feedbackDangerFg: Color = Color(0xFF8E3A22)
        val feedbackDangerBg: Color = Color(0xFFF5D9D0)
        val feedbackDangerBorder: Color = Color(0xFFD9A692)
    }

    // ---- Spacing ----------------------------------------------------------
    @Immutable
    data class Spacing(
        val space1: Dp = 2.dp,
        val space2: Dp = 4.dp,
        val space3: Dp = 8.dp,
        val space4: Dp = 12.dp,
        val space5: Dp = 16.dp,
        val space6: Dp = 20.dp,
        val space7: Dp = 24.dp,
        val space8: Dp = 32.dp,
        val space9: Dp = 40.dp,
        val space10: Dp = 48.dp,
    )
    val spacing: Spacing = Spacing()

    // ---- Radius -----------------------------------------------------------
    @Immutable
    data class Radius(
        val sm: Dp = 4.dp,
        val md: Dp = 6.dp,
        val lg: Dp = 8.dp,
    )
    val radius: Radius = Radius()

    // ---- Typography sizes (sp for text) -----------------------------------
    @Immutable
    data class TextSizes(
        val size12: TextUnit = 12.sp,
        val size14: TextUnit = 14.sp,
        val size16: TextUnit = 16.sp,
        val size20: TextUnit = 20.sp,
        val size28: TextUnit = 28.sp,
        val size40: TextUnit = 40.sp,
    )
    val textSizes: TextSizes = TextSizes()

    // ---- Motion -----------------------------------------------------------
    @Immutable
    data class Motion(
        val durationBaseMs: Int = 280,
        val durationSignatureMs: Int = 320,
    )
    val motion: Motion = Motion()
}
