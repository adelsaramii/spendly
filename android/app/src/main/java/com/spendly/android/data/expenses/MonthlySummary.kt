package com.spendly.android.data.expenses

/**
 * Data the Dashboard needs to render the running-total card + per-category
 * breakdown for the current calendar month.
 *
 * Amounts are carried as minor-unit [Long]s so this model never leaks the
 * precision pitfalls of `Double` into the UI tier. The ViewModel formats
 * them into display strings against [currencyCode].
 *
 * [fromCache] is `true` only when the summary was served from the on-device
 * snapshot while the network was unreachable; see
 * [MonthlySummaryResult.Offline].
 */
data class MonthlySummary(
    val monthLabel: String,
    val totalCents: Long,
    val currencyCode: String,
    val categories: List<CategorySpend>,
    val fromCache: Boolean = false,
)

/** One row in the per-category breakdown on scr_dashbrd1. */
data class CategorySpend(
    val categoryId: String,
    val categoryName: String,
    val amountCents: Long,
    val hueToken: CategoryHue,
)

/**
 * The six muted category hues from the Calm Wallet design system. Mapped to
 * [SpendlyTokens.ColorsLight] / `ColorsDark` entries at the composable layer.
 *
 * The enum is defined here (not in the UI tier) because categories model data
 * carry their assigned hue through the data layer — the API ships it on each
 * category record once the backend endpoint lands.
 */
enum class CategoryHue { Rose, Ochre, Moss, Clay, Slate, Olive }
